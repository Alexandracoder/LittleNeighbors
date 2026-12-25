package com.alexandracoder.littleneighbors.activity.controller;

import com.alexandracoder.littleneighbors.activity.dto.ActivityMapper;
import com.alexandracoder.littleneighbors.activity.dto.ActivityRequestDTO;
import com.alexandracoder.littleneighbors.activity.dto.ActivityResponseDTO;
import com.alexandracoder.littleneighbors.activity.dto.ActivitySyncRunDTO;
import com.alexandracoder.littleneighbors.activity.dto.ActivitySyncStatusDTO;
import com.alexandracoder.littleneighbors.activity.repository.ActivitySyncRunRepository;
import com.alexandracoder.littleneighbors.activity.service.ActivityService;
import com.alexandracoder.littleneighbors.activity.sync.ActivitySyncService;
import com.alexandracoder.littleneighbors.enums.ActivityStatus;
import com.alexandracoder.littleneighbors.shared.exceptions.BusinessLogicException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Moderación de la agenda: revisar lo que llega de fuentes externas y crear/corregir a mano. */
@RestController
@RequestMapping("/api/admin/activities")
@RequiredArgsConstructor
public class AdminActivityController {

    private final ActivityService activityService;
    private final ActivitySyncService syncService;
    private final ActivitySyncRunRepository runRepository;
    private final ActivityMapper activityMapper;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<ActivityResponseDTO>> list(
            @RequestParam(defaultValue = "PENDING") String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by("startsAt").ascending());
        return ResponseEntity.ok(activityService.listByStatus(parseStatus(status), pageable));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ActivityResponseDTO> create(@Valid @RequestBody ActivityRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(activityService.createManual(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ActivityResponseDTO> update(@PathVariable Long id,
                                                      @Valid @RequestBody ActivityRequestDTO dto) {
        return ResponseEntity.ok(activityService.update(id, dto));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> approve(@PathVariable Long id) {
        activityService.approve(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> reject(@PathVariable Long id) {
        activityService.reject(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        activityService.delete(id);
        return ResponseEntity.noContent().build();
    }

    /** Estado de la sincronización y últimas ejecuciones. */
    @GetMapping("/sync")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ActivitySyncStatusDTO> syncStatus() {
        List<ActivitySyncRunDTO> runs = runRepository.findTop10ByOrderByStartedAtDesc().stream()
                .map(activityMapper::toRunResponse)
                .toList();
        return ResponseEntity.ok(new ActivitySyncStatusDTO(
                syncService.isAnySourceConfigured(), syncService.isRunning(), runs));
    }

    /** "Sincronizar ahora": arranca en segundo plano; el resultado aparece en GET /sync. */
    @PostMapping("/sync")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, String>> syncNow() {
        if (!syncService.isAnySourceConfigured()) {
            throw new BusinessLogicException(
                    "No activity feeds are configured (set ACTIVITIES_ICAL_FEEDS)");
        }
        if (!syncService.startAsync("MANUAL")) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("message", "A sync is already running"));
        }
        return ResponseEntity.accepted().body(Map.of("message", "Sync started"));
    }

    private static ActivityStatus parseStatus(String status) {
        try {
            return ActivityStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessLogicException("Unknown status: " + status);
        }
    }
}
