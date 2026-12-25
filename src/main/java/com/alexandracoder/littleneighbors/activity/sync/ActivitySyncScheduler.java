package com.alexandracoder.littleneighbors.activity.sync;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

/**
 * Dispara la comprobación "¿toca sincronizar?". Dos puntos de entrada porque
 * en Render (plan gratuito) el servicio se duerme: el cron diario cubre el
 * caso de servicio despierto, y el arranque cubre el caso de que haya estado
 * dormido (al despertar comprueba si pasó más de una semana sin sincronizar).
 * Si no hay feeds configurados, no hace nada.
 */
@Component
public class ActivitySyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(ActivitySyncScheduler.class);

    private final ActivitySyncService syncService;

    public ActivitySyncScheduler(ActivitySyncService syncService) {
        this.syncService = syncService;
    }

    @Scheduled(cron = "0 30 6 * * *", zone = "Europe/Madrid")
    public void daily() {
        safeRunIfStale();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        // En otro hilo para no retrasar el arranque.
        CompletableFuture.runAsync(this::safeRunIfStale);
    }

    private void safeRunIfStale() {
        try {
            syncService.runIfStale();
        } catch (Exception e) {
            log.warn("No se pudo comprobar la sincronización de actividades: {}", e.getClass().getSimpleName());
        }
    }
}
