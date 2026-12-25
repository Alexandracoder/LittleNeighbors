package com.alexandracoder.littleneighbors.activity.sync;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Fuente de actividades a partir de feeds iCalendar (.ics) públicos: p.ej. el
 * calendario de una biblioteca, de un casal, de una asociación de vecinos o un
 * Google Calendar compartido. Se configuran con la variable de entorno
 * ACTIVITIES_ICAL_FEEDS (URLs https separadas por comas).
 *
 * SEGURIDAD: las URLs de feed pueden llevar un token secreto (p.ej. la
 * "dirección secreta en formato iCal" de Google Calendar). Por eso la URL
 * completa NUNCA se escribe en logs, en mensajes de error ni se guarda como
 * enlace de las actividades: solo se muestra el dominio.
 */
@Component
public class IcalActivitySource implements ActivitySource {

    private static final Logger log = LoggerFactory.getLogger(IcalActivitySource.class);
    private static final String SOURCE_NAME = "ICAL";
    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final int MAX_BYTES = 2 * 1024 * 1024;

    private final List<String> feedUrls;
    private final int horizonDays;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public IcalActivitySource(
            @Value("${app.activities.ical-feeds:}") String feeds,
            @Value("${app.activities.horizon-days:90}") int horizonDays) {
        this.feedUrls = Arrays.stream(feeds.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        this.horizonDays = horizonDays;
    }

    @Override
    public String name() {
        return SOURCE_NAME;
    }

    @Override
    public boolean isConfigured() {
        return !feedUrls.isEmpty();
    }

    @Override
    public FetchResult fetch() {
        List<ActivityCandidate> all = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now(MADRID);

        for (String url : feedUrls) {
            String label = describe(url);
            try {
                String body = download(url);
                IcsParser.ParseResult parsed = IcsParser.parse(body, SOURCE_NAME, now, horizonDays);
                // Los UID solo son únicos dentro de un feed: se prefijan con una
                // marca del feed para que dos feeds no se pisen.
                String feedKey = Integer.toHexString(url.hashCode());
                for (ActivityCandidate c : parsed.candidates()) {
                    all.add(c.withExternalId(feedKey + ":" + c.externalId()));
                }
                log.info("Feed {}: {} actividades importables ({} recurrentes, {} fuera de rango, {} canceladas, {} inválidas omitidas)",
                        label, parsed.candidates().size(), parsed.skippedRecurring(),
                        parsed.skippedOutOfRange(), parsed.skippedCancelled(), parsed.skippedInvalid());
            } catch (FeedException e) {
                errors.add(label + ": " + e.getMessage());
                log.warn("Feed {} no disponible: {}", label, e.getMessage());
            } catch (Exception e) {
                // Solo el tipo de excepción: su mensaje podría contener la URL.
                errors.add(label + ": " + e.getClass().getSimpleName());
                log.warn("Feed {} falló: {}", label, e.getClass().getSimpleName());
            }
        }
        return new FetchResult(all, errors);
    }

    private String download(String url) throws Exception {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new FeedException("URL no válida");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
            throw new FeedException("solo se admiten feeds https");
        }
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "text/calendar, text/plain;q=0.8, */*;q=0.5")
                .header("User-Agent", "LittleNeighbors-ActivitySync/1.0")
                .GET()
                .build();
        HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body()) {
            if (response.statusCode() != 200) {
                throw new FeedException("HTTP " + response.statusCode());
            }
            byte[] data = in.readNBytes(MAX_BYTES + 1);
            if (data.length > MAX_BYTES) {
                throw new FeedException("el feed supera los 2 MB");
            }
            return new String(data, StandardCharsets.UTF_8);
        }
    }

    /** Dominio + marca corta: identifica el feed sin revelar la URL completa. */
    private static String describe(String url) {
        String host;
        try {
            host = URI.create(url).getHost();
        } catch (IllegalArgumentException e) {
            host = null;
        }
        return (host != null ? host : "feed") + " #" + Integer.toHexString(url.hashCode()).substring(0, 4);
    }

    /** Error con mensaje seguro para guardar y mostrar (sin URLs). */
    private static final class FeedException extends IOException {
        private static final long serialVersionUID = 1L;

        FeedException(String message) {
            super(message);
        }
    }
}
