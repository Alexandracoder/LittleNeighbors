package com.alexandracoder.littleneighbors.activity.sync;

import com.alexandracoder.littleneighbors.enums.ActivityCategory;

import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Lector mínimo de calendarios iCalendar (.ics, RFC 5545). Sin dependencias
 * externas ni acceso a red para poder probarlo en aislamiento.
 *
 * Decisiones deliberadas (mejor omitir que publicar un dato incorrecto):
 *  - Los eventos recurrentes (RRULE / RDATE / RECURRENCE-ID) se omiten: expandirlos
 *    bien (excepciones, zonas horarias) es fácil de hacer mal y daría fechas falsas.
 *  - Los cancelados, los ya pasados y los de más allá del horizonte se omiten.
 *  - Todas las horas se convierten a hora local de Madrid.
 */
public final class IcsParser {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");
    private static final DateTimeFormatter DATE_TIME_NO_SECONDS = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmm");
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");

    private IcsParser() {
    }

    public record ParseResult(
            List<ActivityCandidate> candidates,
            int skippedRecurring,
            int skippedOutOfRange,
            int skippedCancelled,
            int skippedInvalid
    ) {
    }

    private record Prop(String name, Map<String, String> params, String value) {
    }

    private record Parsed(LocalDateTime dateTime, boolean allDay) {
    }

    private enum Skip {RECURRING, OUT_OF_RANGE, CANCELLED, INVALID}

    private record Built(ActivityCandidate candidate, Skip skip) {
    }

    public static ParseResult parse(String ics, String sourceName, LocalDateTime now, int horizonDays) {
        List<ActivityCandidate> out = new ArrayList<>();
        int recurring = 0;
        int outOfRange = 0;
        int cancelled = 0;
        int invalid = 0;

        List<Prop> current = null;
        boolean inAlarm = false;
        for (String line : unfold(ics)) {
            String marker = line.trim().toUpperCase(Locale.ROOT);
            if (marker.equals("BEGIN:VEVENT")) {
                current = new ArrayList<>();
                inAlarm = false;
                continue;
            }
            if (marker.equals("END:VEVENT")) {
                if (current != null) {
                    Built built = build(current, sourceName, now, horizonDays);
                    if (built.candidate() != null) {
                        out.add(built.candidate());
                    } else if (built.skip() == Skip.RECURRING) {
                        recurring++;
                    } else if (built.skip() == Skip.OUT_OF_RANGE) {
                        outOfRange++;
                    } else if (built.skip() == Skip.CANCELLED) {
                        cancelled++;
                    } else {
                        invalid++;
                    }
                }
                current = null;
                continue;
            }
            if (current == null) {
                continue;
            }
            // Las alarmas (VALARM) viven dentro del VEVENT y repiten nombres
            // de propiedad como DESCRIPTION: se ignoran enteras.
            if (marker.equals("BEGIN:VALARM")) {
                inAlarm = true;
                continue;
            }
            if (marker.equals("END:VALARM")) {
                inAlarm = false;
                continue;
            }
            if (inAlarm) {
                continue;
            }
            Prop prop = parseProp(line);
            if (prop != null) {
                current.add(prop);
            }
        }
        return new ParseResult(out, recurring, outOfRange, cancelled, invalid);
    }

    private static Built build(List<Prop> props, String sourceName, LocalDateTime now, int horizonDays) {
        if (first(props, "RRULE") != null || first(props, "RDATE") != null
                || first(props, "RECURRENCE-ID") != null) {
            return skip(Skip.RECURRING);
        }
        Prop status = first(props, "STATUS");
        if (status != null && status.value().trim().equalsIgnoreCase("CANCELLED")) {
            return skip(Skip.CANCELLED);
        }

        String title = clean(first(props, "SUMMARY"), 255);
        Prop dtStart = first(props, "DTSTART");
        if (title == null || dtStart == null) {
            return skip(Skip.INVALID);
        }

        Parsed start;
        LocalDateTime endsAt = null;
        try {
            start = parseDate(dtStart);
            Prop dtEnd = first(props, "DTEND");
            if (start.allDay()) {
                // En eventos de día completo DTEND es exclusivo (el día siguiente al último).
                LocalDate lastDay = start.dateTime().toLocalDate();
                if (dtEnd != null) {
                    LocalDate endExclusive = parseDate(dtEnd).dateTime().toLocalDate();
                    if (endExclusive.isAfter(lastDay.plusDays(1))) {
                        lastDay = endExclusive.minusDays(1);
                    }
                }
                // Se guarda hasta las 23:59 para que la agenda no la esconda a las 00:00 de ese día.
                endsAt = lastDay.atTime(23, 59);
            } else if (dtEnd != null) {
                endsAt = parseDate(dtEnd).dateTime();
                if (endsAt.isBefore(start.dateTime())) {
                    endsAt = null;
                }
            }
        } catch (DateTimeException | IllegalArgumentException e) {
            return skip(Skip.INVALID);
        }

        LocalDateTime startsAt = start.dateTime();
        LocalDateTime effectiveEnd = endsAt != null ? endsAt : startsAt;
        if (effectiveEnd.isBefore(now) || startsAt.isAfter(now.plusDays(horizonDays))) {
            return skip(Skip.OUT_OF_RANGE);
        }

        String description = clean(first(props, "DESCRIPTION"), 4000);
        String location = clean(first(props, "LOCATION"), 255);
        String url = cleanUrl(first(props, "URL"));
        Prop categories = first(props, "CATEGORIES");
        ActivityCategory category = inferCategory(title + " " + (categories != null ? categories.value() : ""));

        Prop uid = first(props, "UID");
        String externalId = uid != null && !uid.value().isBlank()
                ? truncate(uid.value().trim(), 200)
                : "h" + Integer.toHexString((title + "|" + startsAt).hashCode());

        return new Built(new ActivityCandidate(sourceName, externalId, title, description, category,
                startsAt, endsAt, location, url), null);
    }

    private static Built skip(Skip reason) {
        return new Built(null, reason);
    }

    // ---- fechas ----------------------------------------------------------

    private static Parsed parseDate(Prop p) {
        String v = p.value().trim();
        boolean dateOnly = "DATE".equalsIgnoreCase(p.params().get("VALUE"))
                || (v.length() == 8 && v.indexOf('T') < 0);
        if (dateOnly) {
            return new Parsed(LocalDate.parse(v.substring(0, 8), DateTimeFormatter.BASIC_ISO_DATE).atStartOfDay(), true);
        }
        boolean utc = v.endsWith("Z") || v.endsWith("z");
        String local = utc ? v.substring(0, v.length() - 1) : v;
        LocalDateTime ldt = local.length() == 13
                ? LocalDateTime.parse(local, DATE_TIME_NO_SECONDS)
                : LocalDateTime.parse(local, DATE_TIME);

        ZoneId zone = MADRID;
        if (utc) {
            zone = ZoneOffset.UTC;
        } else {
            String tzid = p.params().get("TZID");
            if (tzid != null) {
                try {
                    zone = ZoneId.of(tzid);
                } catch (DateTimeException e) {
                    zone = MADRID; // zonas no estándar (p.ej. de Outlook): se asume Madrid
                }
            }
        }
        return new Parsed(ldt.atZone(zone).withZoneSameInstant(MADRID).toLocalDateTime(), false);
    }

    // ---- texto -----------------------------------------------------------

    private static List<String> unfold(String ics) {
        String normalized = ics.replace("\r\n", "\n").replace('\r', '\n');
        List<String> out = new ArrayList<>();
        for (String raw : normalized.split("\n", -1)) {
            if (!out.isEmpty() && !raw.isEmpty() && (raw.charAt(0) == ' ' || raw.charAt(0) == '\t')) {
                out.set(out.size() - 1, out.get(out.size() - 1) + raw.substring(1));
            } else {
                out.add(raw);
            }
        }
        return out;
    }

    private static Prop parseProp(String line) {
        int colon = -1;
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ':' && !inQuotes) {
                colon = i;
                break;
            }
        }
        if (colon <= 0) {
            return null;
        }
        List<String> head = splitOutsideQuotes(line.substring(0, colon), ';');
        String name = head.get(0).trim().toUpperCase(Locale.ROOT);
        Map<String, String> params = new HashMap<>();
        for (int i = 1; i < head.size(); i++) {
            String part = head.get(i);
            int eq = part.indexOf('=');
            if (eq > 0) {
                String key = part.substring(0, eq).trim().toUpperCase(Locale.ROOT);
                String val = part.substring(eq + 1).trim();
                if (val.length() >= 2 && val.startsWith("\"") && val.endsWith("\"")) {
                    val = val.substring(1, val.length() - 1);
                }
                params.put(key, val);
            }
        }
        return new Prop(name, params, line.substring(colon + 1));
    }

    private static List<String> splitOutsideQuotes(String s, char sep) {
        List<String> parts = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
                sb.append(c);
            } else if (c == sep && !inQuotes) {
                parts.add(sb.toString());
                sb.setLength(0);
            } else {
                sb.append(c);
            }
        }
        parts.add(sb.toString());
        return parts;
    }

    private static Prop first(List<Prop> props, String name) {
        for (Prop p : props) {
            if (p.name().equals(name)) {
                return p;
            }
        }
        return null;
    }

    /** Desescapa, quita etiquetas HTML sueltas, normaliza espacios y recorta. Null si queda vacío. */
    private static String clean(Prop p, int maxLength) {
        if (p == null) {
            return null;
        }
        String text = HTML_TAG.matcher(unescape(p.value())).replaceAll("");
        text = text.replaceAll("[ \\t]+", " ").replaceAll(" ?\\n ?", "\n").replaceAll("\\n{3,}", "\n\n").trim();
        return text.isEmpty() ? null : truncate(text, maxLength);
    }

    private static String cleanUrl(Prop p) {
        if (p == null) {
            return null;
        }
        String url = p.value().trim();
        String lower = url.toLowerCase(Locale.ROOT);
        boolean web = lower.startsWith("https://") || lower.startsWith("http://");
        return web && url.length() <= 2048 ? url : null;
    }

    private static String unescape(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(i + 1);
                if (n == 'n' || n == 'N') {
                    sb.append('\n');
                    i++;
                } else if (n == ',' || n == ';' || n == '\\') {
                    sb.append(n);
                    i++;
                } else {
                    sb.append(c);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    // ---- categoría (heurística simple por palabras clave; sin IA) --------

    static ActivityCategory inferCategory(String text) {
        String t = MARKS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("")
                .toLowerCase(Locale.ROOT);
        if (containsAny(t, "teatro", "titere", "marioneta", "theatre", "theater", "guinol")) {
            return ActivityCategory.THEATRE;
        }
        if (containsAny(t, "taller", "workshop", "manualidad", "obrador")) {
            return ActivityCategory.WORKSHOP;
        }
        if (containsAny(t, "musica", "concierto", "music", "concert", "coro")) {
            return ActivityCategory.MUSIC;
        }
        if (containsAny(t, "deporte", "sport", "futbol", "natacion", "carrera", "baloncesto")) {
            return ActivityCategory.SPORT;
        }
        if (containsAny(t, "naturaleza", "parque", "excursion", "senderismo", "outdoor", "huerto", "playa")) {
            return ActivityCategory.OUTDOOR;
        }
        if (containsAny(t, "cuentacuentos", "cuento", "biblioteca", "lectura", "museo", "exposicion", "cine", "planetario")) {
            return ActivityCategory.CULTURE;
        }
        if (containsAny(t, "fiesta", "festival", "fallas", "navidad", "cabalgata", "carnaval", "verbena", "reyes magos", "belen")) {
            return ActivityCategory.FESTIVAL;
        }
        return ActivityCategory.OTHER;
    }

    private static boolean containsAny(String text, String... needles) {
        for (String n : needles) {
            if (text.contains(n)) {
                return true;
            }
        }
        return false;
    }
}
