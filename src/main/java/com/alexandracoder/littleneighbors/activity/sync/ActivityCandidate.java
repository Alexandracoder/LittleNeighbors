package com.alexandracoder.littleneighbors.activity.sync;

import com.alexandracoder.littleneighbors.enums.ActivityCategory;

import java.time.LocalDateTime;

/**
 * Actividad tal como la entrega una fuente externa, antes de guardarla.
 * Solo lleva lo que la fuente sabe de verdad: edades, precio y barrio los
 * completa un admin al revisarla.
 */
public record ActivityCandidate(
        String sourceName,
        String externalId,
        String title,
        String description,
        ActivityCategory category,
        LocalDateTime startsAt,
        LocalDateTime endsAt,
        String venueName,
        // Enlace propio del evento (nunca el del feed: puede llevar un token secreto).
        String sourceUrl
) {
    public ActivityCandidate withExternalId(String newExternalId) {
        return new ActivityCandidate(sourceName, newExternalId, title, description, category,
                startsAt, endsAt, venueName, sourceUrl);
    }
}
