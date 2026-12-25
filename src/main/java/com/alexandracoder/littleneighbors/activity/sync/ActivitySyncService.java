package com.alexandracoder.littleneighbors.activity.sync;

import com.alexandracoder.littleneighbors.activity.entity.ActivitySyncRunEntity;
import com.alexandracoder.littleneighbors.activity.repository.ActivitySyncRunRepository;
import com.alexandracoder.littleneighbors.email.service.EmailService;
import com.alexandracoder.littleneighbors.enums.SyncRunStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Sincroniza las fuentes externas de actividades. Todo lo que trae entra como
 * PENDING: la IA o el feed proponen, un admin aprueba.
 *
 * Se ejecuta cuando hace falta (si la última sincronización buena tiene más de
 * N días), no a una hora fija: así funciona aunque Render duerma el servicio
 * (al despertar, ActivitySyncScheduler comprueba si toca).
 */
@Service
public class ActivitySyncService {

    private static final Logger log = LoggerFactory.getLogger(ActivitySyncService.class);
    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    private final List<ActivitySource> sources;
    private final ActivitySyncRunRepository runRepository;
    private final ActivityIngestionWriter writer;
    private final EmailService emailService;
    private final int syncIntervalDays;
    private final String alertEmail;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public ActivitySyncService(
            List<ActivitySource> sources,
            ActivitySyncRunRepository runRepository,
            ActivityIngestionWriter writer,
            EmailService emailService,
            @Value("${app.activities.sync-interval-days:7}") int syncIntervalDays,
            @Value("${app.activities.alert-email:}") String alertEmail) {
        this.sources = sources;
        this.runRepository = runRepository;
        this.writer = writer;
        this.emailService = emailService;
        this.syncIntervalDays = syncIntervalDays;
        this.alertEmail = alertEmail;
    }

    public boolean isAnySourceConfigured() {
        return sources.stream().anyMatch(ActivitySource::isConfigured);
    }

    public boolean isRunning() {
        return running.get();
    }

    /** Lanza una sincronización en segundo plano. False si ya hay una en marcha. */
    public boolean startAsync(String trigger) {
        if (running.get()) {
            return false;
        }
        CompletableFuture.runAsync(() -> runAll(trigger));
        return true;
    }

    /** Sincroniza solo si no hay una buena reciente. Seguro de llamar muchas veces. */
    public void runIfStale() {
        if (!isAnySourceConfigured()) {
            return;
        }
        Optional<ActivitySyncRunEntity> last =
                runRepository.findFirstByStatusOrderByFinishedAtDesc(SyncRunStatus.SUCCESS);
        LocalDateTime threshold = LocalDateTime.now(MADRID).minusDays(syncIntervalDays);
        boolean stale = last.isEmpty()
                || last.get().getFinishedAt() == null
                || last.get().getFinishedAt().isBefore(threshold);
        if (stale) {
            runAll("SCHEDULED");
        }
    }

    public void runAll(String trigger) {
        if (!running.compareAndSet(false, true)) {
            log.info("Ya hay una sincronización de actividades en marcha; se omite esta.");
            return;
        }
        try {
            for (ActivitySource source : sources) {
                if (source.isConfigured()) {
                    runSource(source, trigger);
                }
            }
        } catch (Exception e) {
            log.error("Error inesperado en la sincronización de actividades", e);
        } finally {
            running.set(false);
        }
    }

    private void runSource(ActivitySource source, String trigger) {
        ActivitySyncRunEntity run = new ActivitySyncRunEntity();
        run.setSourceName(source.name());
        run.setTriggerType(trigger);
        run.setStartedAt(LocalDateTime.now(MADRID));
        run.setStatus(SyncRunStatus.RUNNING);
        run = runRepository.save(run);

        List<String> problems = new ArrayList<>();
        int fetched = 0;
        int created = 0;
        int updated = 0;
        boolean failed = false;

        try {
            ActivitySource.FetchResult result = source.fetch();
            problems.addAll(result.errors());
            fetched = result.candidates().size();
            for (ActivityCandidate candidate : result.candidates()) {
                try {
                    ActivityIngestionWriter.Outcome outcome = writer.upsert(candidate);
                    if (outcome == ActivityIngestionWriter.Outcome.CREATED) {
                        created++;
                    } else if (outcome == ActivityIngestionWriter.Outcome.UPDATED) {
                        updated++;
                    }
                } catch (Exception e) {
                    problems.add("No se pudo guardar \"" + abbreviate(candidate.title(), 40) + "\": "
                            + e.getClass().getSimpleName());
                    log.warn("No se pudo guardar una actividad de {}: {}", source.name(), e.getClass().getSimpleName());
                }
            }
            // Si no llegó nada Y hubo errores, la fuente está caída: cuenta como fallo
            // (así no se da por buena una sincronización que no trajo nada por un error).
            failed = fetched == 0 && !result.errors().isEmpty();
        } catch (Exception e) {
            failed = true;
            problems.add("Error al sincronizar: " + e.getClass().getSimpleName());
            log.error("Falló la sincronización de {}", source.name(), e);
        }

        run.setFetchedCount(fetched);
        run.setCreatedCount(created);
        run.setUpdatedCount(updated);
        run.setStatus(failed ? SyncRunStatus.FAILED : SyncRunStatus.SUCCESS);
        run.setErrorMessage(problems.isEmpty() ? null : abbreviate(String.join(" | ", problems), 1000));
        run.setFinishedAt(LocalDateTime.now(MADRID));
        runRepository.save(run);

        log.info("Sincronización {} terminada: {} encontradas, {} nuevas, {} actualizadas, {} problemas",
                source.name(), fetched, created, updated, problems.size());
        if (!problems.isEmpty()) {
            sendAlert(source.name(), failed, problems);
        }
    }

    private void sendAlert(String sourceName, boolean failed, List<String> problems) {
        if (alertEmail == null || alertEmail.isBlank()) {
            return;
        }
        try {
            StringBuilder body = new StringBuilder("<p>La sincronización de actividades (")
                    .append(HtmlUtils.htmlEscape(sourceName)).append(") ")
                    .append(failed ? "<strong>ha fallado</strong>" : "terminó con avisos")
                    .append(".</p><ul>");
            for (String p : problems) {
                body.append("<li>").append(HtmlUtils.htmlEscape(p)).append("</li>");
            }
            body.append("</ul><p>Puedes verlo en el panel de admin, en Agenda.</p>");
            emailService.sendEmail(alertEmail,
                    "[Little Neighbors] " + (failed ? "Falló" : "Avisos en") + " la sincronización de actividades",
                    body.toString());
        } catch (Exception e) {
            log.warn("No se pudo enviar el aviso de la sincronización: {}", e.getClass().getSimpleName());
        }
    }

    private static String abbreviate(String s, int max) {
        return s == null ? "" : (s.length() <= max ? s : s.substring(0, max - 1) + "…");
    }
}
