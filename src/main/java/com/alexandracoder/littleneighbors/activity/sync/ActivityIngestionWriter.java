package com.alexandracoder.littleneighbors.activity.sync;

import com.alexandracoder.littleneighbors.activity.entity.ActivityEntity;
import com.alexandracoder.littleneighbors.activity.repository.ActivityRepository;
import com.alexandracoder.littleneighbors.enums.ActivityCategory;
import com.alexandracoder.littleneighbors.enums.ActivityStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;
import java.util.Optional;

/**
 * Guarda una actividad venida de una fuente. Va en su propia clase (y su propia
 * transacción por actividad) para que una fila defectuosa no deshaga las demás.
 */
@Service
@RequiredArgsConstructor
public class ActivityIngestionWriter {

    public enum Outcome {CREATED, UPDATED, UNCHANGED}

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    private final ActivityRepository activityRepository;

    @Transactional
    public Outcome upsert(ActivityCandidate c) {
        LocalDateTime now = LocalDateTime.now(MADRID);
        Optional<ActivityEntity> existing =
                activityRepository.findBySourceNameAndExternalId(c.sourceName(), c.externalId());

        if (existing.isEmpty()) {
            // Lo que llega de fuera nunca se publica solo: entra PENDING y lo revisa un admin.
            activityRepository.save(ActivityEntity.builder()
                    .title(c.title())
                    .description(c.description())
                    .category(c.category() != null ? c.category() : ActivityCategory.OTHER)
                    .startsAt(c.startsAt())
                    .endsAt(c.endsAt())
                    .venueName(c.venueName())
                    .sourceName(c.sourceName())
                    .sourceUrl(c.sourceUrl())
                    .externalId(c.externalId())
                    .status(ActivityStatus.PENDING)
                    .fetchedAt(now)
                    .build());
            return Outcome.CREATED;
        }

        ActivityEntity activity = existing.get();
        activity.setFetchedAt(now);

        // Una que el admin rechazó no se vuelve a proponer.
        if (activity.getStatus() == ActivityStatus.REJECTED) {
            return Outcome.UNCHANGED;
        }

        boolean keyFactsChanged =
                !Objects.equals(activity.getTitle(), c.title())
                        || !Objects.equals(activity.getStartsAt(), c.startsAt())
                        || !Objects.equals(activity.getEndsAt(), c.endsAt())
                        || !Objects.equals(activity.getVenueName(), c.venueName());
        if (!keyFactsChanged) {
            return Outcome.UNCHANGED;
        }

        activity.setTitle(c.title());
        activity.setDescription(c.description());
        activity.setStartsAt(c.startsAt());
        activity.setEndsAt(c.endsAt());
        activity.setVenueName(c.venueName());
        activity.setSourceUrl(c.sourceUrl());
        // Cambió la fecha/lugar en la fuente: si ya estaba publicada, vuelve a revisión
        // para no seguir mostrando un dato desactualizado. Edades, categoría, barrio y
        // precio (que puso el admin) no se tocan.
        if (activity.getStatus() == ActivityStatus.APPROVED) {
            activity.setStatus(ActivityStatus.PENDING);
        }
        return Outcome.UPDATED;
    }
}
