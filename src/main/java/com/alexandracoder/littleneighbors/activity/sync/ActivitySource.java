package com.alexandracoder.littleneighbors.activity.sync;

import java.util.List;

/** Una fuente externa de actividades (p.ej. feeds iCal). */
public interface ActivitySource {

    /** Nombre corto que se guarda en activities.source_name (p.ej. "ICAL"). */
    String name();

    /** Si tiene algo que sincronizar (p.ej. hay feeds configurados). */
    boolean isConfigured();

    FetchResult fetch();

    /**
     * Resultado de una descarga: las actividades encontradas y los problemas
     * que hubo por el camino (un feed caído no debe tumbar a los demás).
     * Los mensajes de error NUNCA deben incluir URLs completas.
     */
    record FetchResult(List<ActivityCandidate> candidates, List<String> errors) {
    }
}
