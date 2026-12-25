package com.alexandracoder.littleneighbors.activity.sync;

import com.alexandracoder.littleneighbors.enums.ActivityCategory;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class IcsParserTest {

    // "Hoy" fijo para que los tests no dependan del reloj.
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 22, 12, 0);

    private static String cal(String... events) {
        StringBuilder sb = new StringBuilder("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//test//ES\r\n");
        for (String e : events) {
            sb.append("BEGIN:VEVENT\r\n").append(e).append("END:VEVENT\r\n");
        }
        return sb.append("END:VCALENDAR\r\n").toString();
    }

    private static IcsParser.ParseResult parse(String ics) {
        return IcsParser.parse(ics, "ICAL", NOW, 90);
    }

    @Test
    void convierteUtcAHoraDeMadridEnInvierno() {
        var r = parse(cal("UID:a1\r\nSUMMARY:Cuentacuentos\r\nDTSTART:20261224T170000Z\r\nDTEND:20261224T183000Z\r\n"));
        assertEquals(1, r.candidates().size());
        assertEquals(LocalDateTime.of(2026, 12, 24, 18, 0), r.candidates().get(0).startsAt());
        assertEquals(LocalDateTime.of(2026, 12, 24, 19, 30), r.candidates().get(0).endsAt());
    }

    @Test
    void convierteUtcAHoraDeMadridEnVeranoConHorizonteLargo() {
        var r = IcsParser.parse(cal("UID:a2\r\nSUMMARY:Verano\r\nDTSTART:20270715T100000Z\r\n"), "ICAL", NOW, 400);
        assertEquals(LocalDateTime.of(2027, 7, 15, 12, 0), r.candidates().get(0).startsAt());
    }

    @Test
    void respetaTzidEuropaMadrid() {
        var r = parse(cal("UID:a3\r\nSUMMARY:Taller\r\nDTSTART;TZID=Europe/Madrid:20261224T170000\r\n"));
        assertEquals(LocalDateTime.of(2026, 12, 24, 17, 0), r.candidates().get(0).startsAt());
    }

    @Test
    void tzidDeOtraZonaSeConvierteAMadrid() {
        var r = parse(cal("UID:a4\r\nSUMMARY:Londres\r\nDTSTART;TZID=Europe/London:20261224T170000\r\n"));
        assertEquals(LocalDateTime.of(2026, 12, 24, 18, 0), r.candidates().get(0).startsAt());
    }

    @Test
    void tzidNoEstandarSeAsumeMadridSinFallar() {
        var r = parse(cal("UID:a5\r\nSUMMARY:Outlook\r\nDTSTART;TZID=W. Europe Standard Time:20261224T170000\r\n"));
        assertEquals(1, r.candidates().size());
        assertEquals(LocalDateTime.of(2026, 12, 24, 17, 0), r.candidates().get(0).startsAt());
    }

    @Test
    void diaCompletoDeUnSoloDiaTerminaALas2359() {
        var r = parse(cal("UID:b1\r\nSUMMARY:Fiesta\r\nDTSTART;VALUE=DATE:20261224\r\nDTEND;VALUE=DATE:20261225\r\n"));
        var c = r.candidates().get(0);
        assertEquals(LocalDateTime.of(2026, 12, 24, 0, 0), c.startsAt());
        assertEquals(LocalDateTime.of(2026, 12, 24, 23, 59), c.endsAt());
    }

    @Test
    void diaCompletoMultidiaUsaElUltimoDiaReal() {
        var r = parse(cal("UID:b2\r\nSUMMARY:Campus\r\nDTSTART;VALUE=DATE:20261224\r\nDTEND;VALUE=DATE:20261227\r\n"));
        assertEquals(LocalDateTime.of(2026, 12, 26, 23, 59), r.candidates().get(0).endsAt());
    }

    @Test
    void diaCompletoDeHoyNoSeConsideraPasado() {
        var r = parse(cal("UID:b3\r\nSUMMARY:Hoy\r\nDTSTART;VALUE=DATE:20261122\r\n"));
        assertEquals(1, r.candidates().size());
    }

    @Test
    void desdoblaLineasYDesescapa() {
        String ics = cal("UID:c1\r\nSUMMARY:Taller de cuentos\\, mu\r\n sica y m\\;s\r\n"
                + "DESCRIPTION:Linea 1\\nLinea 2 con \\\\ barra\r\nDTSTART:20261224T170000Z\r\n");
        var c = parse(ics).candidates().get(0);
        assertEquals("Taller de cuentos, musica y m;s", c.title());
        assertEquals("Linea 1\nLinea 2 con \\ barra", c.description());
    }

    @Test
    void quitaEtiquetasHtmlDeLaDescripcion() {
        var c = parse(cal("UID:c2\r\nSUMMARY:X\r\nDESCRIPTION:<p>Hola <b>mundo</b></p>\r\nDTSTART:20261224T170000Z\r\n"))
                .candidates().get(0);
        assertEquals("Hola mundo", c.description());
    }

    @Test
    void ignoraLaDescripcionDeLasAlarmas() {
        var c = parse(cal("UID:c3\r\nSUMMARY:Con alarma\r\nDESCRIPTION:Descripcion real\r\nDTSTART:20261224T170000Z\r\n"
                + "BEGIN:VALARM\r\nACTION:DISPLAY\r\nDESCRIPTION:Recordatorio\r\nTRIGGER:-PT15M\r\nEND:VALARM\r\n"))
                .candidates().get(0);
        assertEquals("Descripcion real", c.description());
    }

    @Test
    void omiteRecurrentesCanceladosPasadosYLejanos() {
        String ics = cal(
                "UID:d1\r\nSUMMARY:Recurrente\r\nDTSTART:20261224T170000Z\r\nRRULE:FREQ=WEEKLY\r\n",
                "UID:d2\r\nSUMMARY:Cancelado\r\nDTSTART:20261224T170000Z\r\nSTATUS:CANCELLED\r\n",
                "UID:d3\r\nSUMMARY:Pasado\r\nDTSTART:20260101T100000Z\r\nDTEND:20260101T110000Z\r\n",
                "UID:d4\r\nSUMMARY:Lejano\r\nDTSTART:20290101T100000Z\r\n",
                "UID:d5\r\nSUMMARY:Valido\r\nDTSTART:20261224T170000Z\r\n");
        var r = parse(ics);
        assertEquals(1, r.candidates().size());
        assertEquals("Valido", r.candidates().get(0).title());
        assertEquals(1, r.skippedRecurring());
        assertEquals(1, r.skippedCancelled());
        assertEquals(2, r.skippedOutOfRange());
        assertEquals(0, r.skippedInvalid());
    }

    @Test
    void eventoEnCursoNoSeConsideraPasado() {
        var r = parse(cal("UID:e1\r\nSUMMARY:En curso\r\nDTSTART:20261122T100000Z\r\nDTEND:20261122T150000Z\r\n"));
        assertEquals(1, r.candidates().size());
    }

    @Test
    void eventosInvalidosNoTumbanElResto() {
        String ics = cal(
                "UID:f1\r\nDTSTART:20261224T170000Z\r\n",                       // sin SUMMARY
                "UID:f2\r\nSUMMARY:Sin fecha\r\n",                              // sin DTSTART
                "UID:f3\r\nSUMMARY:Fecha rota\r\nDTSTART:no-es-una-fecha\r\n",  // fecha basura
                "UID:f4\r\nSUMMARY:Bueno\r\nDTSTART:20261224T170000Z\r\n");
        var r = parse(ics);
        assertEquals(1, r.candidates().size());
        assertEquals(3, r.skippedInvalid());
    }

    @Test
    void sinUidGeneraUnIdEstableYDistintoPorEvento() {
        String ev = "SUMMARY:Sin uid\r\nDTSTART:20261224T170000Z\r\n";
        String id1 = parse(cal(ev)).candidates().get(0).externalId();
        String id2 = parse(cal(ev)).candidates().get(0).externalId();
        String id3 = parse(cal("SUMMARY:Otro\r\nDTSTART:20261224T170000Z\r\n")).candidates().get(0).externalId();
        assertNotNull(id1);
        assertEquals(id1, id2);
        assertNotEquals(id1, id3);
    }

    @Test
    void soloAceptaEnlacesHttpOHttps() {
        String base = "UID:g%d\r\nSUMMARY:E\r\nDTSTART:20261224T170000Z\r\nURL:%s\r\n";
        assertEquals("https://ejemplo.es/evento?id=1",
                parse(cal(String.format(base, 1, "https://ejemplo.es/evento?id=1"))).candidates().get(0).sourceUrl());
        assertNull(parse(cal(String.format(base, 2, "javascript:alert(1)"))).candidates().get(0).sourceUrl());
        assertNull(parse(cal(String.format(base, 3, "mailto:a@b.es"))).candidates().get(0).sourceUrl());
    }

    @Test
    void infiereCategoriaPorPalabrasClaveIgnorandoAcentos() {
        assertEquals(ActivityCategory.THEATRE, IcsParser.inferCategory("Teatro de títeres"));
        assertEquals(ActivityCategory.WORKSHOP, IcsParser.inferCategory("Taller de manualidades"));
        assertEquals(ActivityCategory.MUSIC, IcsParser.inferCategory("Concierto en familia"));
        assertEquals(ActivityCategory.CULTURE, IcsParser.inferCategory("Cuentacuentos en la biblioteca"));
        assertEquals(ActivityCategory.FESTIVAL, IcsParser.inferCategory("Cabalgata de Reyes Magos"));
        assertEquals(ActivityCategory.OUTDOOR, IcsParser.inferCategory("Excursión al parque"));
        assertEquals(ActivityCategory.OTHER, IcsParser.inferCategory("Algo distinto"));
    }

    @Test
    void aceptaCalendarioVacioOSinEventos() {
        assertEquals(0, parse("").candidates().size());
        assertEquals(0, parse("BEGIN:VCALENDAR\r\nEND:VCALENDAR\r\n").candidates().size());
    }

    @Test
    void aceptaSaltosDeLineaSoloLfOCr() {
        String lf = cal("UID:h1\r\nSUMMARY:LF\r\nDTSTART:20261224T170000Z\r\n").replace("\r\n", "\n");
        assertEquals(1, parse(lf).candidates().size());
    }

    @Test
    void recortaTitulosMuyLargos() {
        String longTitle = "A".repeat(400);
        var c = parse(cal("UID:i1\r\nSUMMARY:" + longTitle + "\r\nDTSTART:20261224T170000Z\r\n")).candidates().get(0);
        assertEquals(255, c.title().length());
    }
}
