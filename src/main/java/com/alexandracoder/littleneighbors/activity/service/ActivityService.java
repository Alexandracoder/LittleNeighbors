package com.alexandracoder.littleneighbors.activity.service;

import com.alexandracoder.littleneighbors.activity.dto.ActivityRequestDTO;
import com.alexandracoder.littleneighbors.activity.dto.ActivityResponseDTO;
import com.alexandracoder.littleneighbors.enums.ActivityCategory;
import com.alexandracoder.littleneighbors.enums.ActivityStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ActivityService {

    /** Agenda pública: solo aprobadas y que aún no han terminado. */
    Page<ActivityResponseDTO> listUpcoming(Integer childAgeYears, Long neighborhoodId,
                                           ActivityCategory category, Pageable pageable);

    /** Admin: listado por estado (PENDING, APPROVED, REJECTED). */
    Page<ActivityResponseDTO> listByStatus(ActivityStatus status, Pageable pageable);

    /** Admin: alta manual, se publica directamente (APPROVED). */
    ActivityResponseDTO createManual(ActivityRequestDTO dto);

    /** Admin: corregir los datos de una actividad (p.ej. añadir edades antes de aprobar). */
    ActivityResponseDTO update(Long id, ActivityRequestDTO dto);

    void approve(Long id);

    void reject(Long id);

    void delete(Long id);
}
