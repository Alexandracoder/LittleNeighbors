package com.alexandracoder.littleneighbors.activity.controller;

import com.alexandracoder.littleneighbors.activity.dto.ActivityResponseDTO;
import com.alexandracoder.littleneighbors.activity.service.ActivityService;
import com.alexandracoder.littleneighbors.enums.ActivityCategory;
import com.alexandracoder.littleneighbors.shared.exceptions.BusinessLogicException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;

/** Agenda de actividades para niños: solo aprobadas y aún vigentes. Requiere sesión. */
@RestController
@RequestMapping("/api/activities")
@RequiredArgsConstructor
public class ActivityController {

    private final ActivityService activityService;

    @GetMapping
    public ResponseEntity<Page<ActivityResponseDTO>> list(
            @RequestParam(required = false) Integer age,
            @RequestParam(required = false) Long neighborhoodId,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        // El orden es siempre por fecha y el tamaño está acotado: no se acepta
        // "sort" del cliente (una propiedad inexistente acabaría en un 500).
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50),
                Sort.by("startsAt").ascending());
        return ResponseEntity.ok(
                activityService.listUpcoming(age, neighborhoodId, parseCategory(category), pageable));
    }

    private static ActivityCategory parseCategory(String category) {
        if (category == null || category.isBlank()) {
            return null;
        }
        try {
            return ActivityCategory.valueOf(category.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessLogicException("Unknown category: " + category);
        }
    }
}
