package com.alexandracoder.littleneighbors.activity.service;

import com.alexandracoder.littleneighbors.activity.dto.ActivityMapper;
import com.alexandracoder.littleneighbors.activity.dto.ActivityRequestDTO;
import com.alexandracoder.littleneighbors.activity.dto.ActivityResponseDTO;
import com.alexandracoder.littleneighbors.activity.entity.ActivityEntity;
import com.alexandracoder.littleneighbors.activity.repository.ActivityRepository;
import com.alexandracoder.littleneighbors.activity.repository.ActivitySpecifications;
import com.alexandracoder.littleneighbors.enums.ActivityCategory;
import com.alexandracoder.littleneighbors.enums.ActivityStatus;
import com.alexandracoder.littleneighbors.neighborhood.entity.NeighborhoodEntity;
import com.alexandracoder.littleneighbors.neighborhood.repository.NeighborhoodRepository;
import com.alexandracoder.littleneighbors.shared.exceptions.BusinessLogicException;
import com.alexandracoder.littleneighbors.shared.exceptions.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;

@Service
@RequiredArgsConstructor
public class ActivityServiceImpl implements ActivityService {

    // El servidor (Render) corre en UTC; las fechas de la agenda son hora
    // local de Madrid, así que "ahora" se calcula siempre en esa zona.
    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    private final ActivityRepository activityRepository;
    private final NeighborhoodRepository neighborhoodRepository;
    private final ActivityMapper activityMapper;

    @Override
    @Transactional(readOnly = true)
    public Page<ActivityResponseDTO> listUpcoming(Integer childAgeYears, Long neighborhoodId,
                                                  ActivityCategory category, Pageable pageable) {
        LocalDateTime now = LocalDateTime.now(MADRID);
        Specification<ActivityEntity> spec = Specification
                .where(ActivitySpecifications.hasStatus(ActivityStatus.APPROVED))
                .and(ActivitySpecifications.notFinishedBefore(now))
                .and(ActivitySpecifications.suitableForAge(childAgeYears))
                .and(ActivitySpecifications.inNeighborhoodOrCitywide(neighborhoodId))
                .and(ActivitySpecifications.hasCategory(category));
        return activityRepository.findAll(spec, pageable).map(activityMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ActivityResponseDTO> listByStatus(ActivityStatus status, Pageable pageable) {
        Specification<ActivityEntity> spec = ActivitySpecifications.hasStatus(status);
        return activityRepository.findAll(spec, pageable).map(activityMapper::toResponse);
    }

    @Override
    @Transactional
    public ActivityResponseDTO createManual(ActivityRequestDTO dto) {
        validate(dto);
        ActivityEntity entity = ActivityEntity.builder()
                .sourceName("MANUAL")
                .status(ActivityStatus.APPROVED)
                .build();
        applyDto(entity, dto);
        return activityMapper.toResponse(activityRepository.save(entity));
    }

    @Override
    @Transactional
    public ActivityResponseDTO update(Long id, ActivityRequestDTO dto) {
        validate(dto);
        ActivityEntity entity = findOrThrow(id);
        applyDto(entity, dto);
        return activityMapper.toResponse(activityRepository.save(entity));
    }

    @Override
    @Transactional
    public void approve(Long id) {
        ActivityEntity entity = findOrThrow(id);
        entity.setStatus(ActivityStatus.APPROVED);
        activityRepository.save(entity);
    }

    @Override
    @Transactional
    public void reject(Long id) {
        ActivityEntity entity = findOrThrow(id);
        entity.setStatus(ActivityStatus.REJECTED);
        activityRepository.save(entity);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        activityRepository.delete(findOrThrow(id));
    }

    private ActivityEntity findOrThrow(Long id) {
        return activityRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Activity not found with id: " + id));
    }

    private void validate(ActivityRequestDTO dto) {
        if (dto.endsAt() != null && dto.endsAt().isBefore(dto.startsAt())) {
            throw new BusinessLogicException("The end date cannot be before the start date");
        }
        if (dto.minAgeYears() != null && dto.maxAgeYears() != null
                && dto.minAgeYears() > dto.maxAgeYears()) {
            throw new BusinessLogicException("The minimum age cannot be greater than the maximum age");
        }
    }

    private void applyDto(ActivityEntity entity, ActivityRequestDTO dto) {
        NeighborhoodEntity neighborhood = null;
        if (dto.neighborhoodId() != null) {
            neighborhood = neighborhoodRepository.findById(dto.neighborhoodId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Neighborhood not found with id: " + dto.neighborhoodId()));
        }
        entity.setTitle(dto.title().trim());
        entity.setDescription(blankToNull(dto.description()));
        entity.setCategory(dto.category() != null ? dto.category() : ActivityCategory.OTHER);
        entity.setStartsAt(dto.startsAt());
        entity.setEndsAt(dto.endsAt());
        entity.setVenueName(blankToNull(dto.venueName()));
        entity.setAddress(blankToNull(dto.address()));
        entity.setNeighborhood(neighborhood);
        entity.setCityName(blankToNull(dto.cityName()));
        entity.setMinAgeYears(dto.minAgeYears());
        entity.setMaxAgeYears(dto.maxAgeYears());
        entity.setPriceInfo(blankToNull(dto.priceInfo()));
        entity.setSourceUrl(blankToNull(dto.sourceUrl()));
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
