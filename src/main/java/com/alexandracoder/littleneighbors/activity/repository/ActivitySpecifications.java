package com.alexandracoder.littleneighbors.activity.repository;

import com.alexandracoder.littleneighbors.activity.entity.ActivityEntity;
import com.alexandracoder.littleneighbors.enums.ActivityCategory;
import com.alexandracoder.littleneighbors.enums.ActivityStatus;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;

/**
 * Filtros de la agenda. Los que reciben un valor opcional devuelven null
 * cuando no hay valor, y Specification.and(null) simplemente lo ignora —
 * así se evita el "(:param is null or ...)" de JPQL, que con parámetros
 * null falla en PostgreSQL con Hibernate 6.
 */
public final class ActivitySpecifications {

    private ActivitySpecifications() {
    }

    public static Specification<ActivityEntity> hasStatus(ActivityStatus status) {
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    /** Aún no ha terminado: usa ends_at si existe, y si no starts_at. */
    public static Specification<ActivityEntity> notFinishedBefore(LocalDateTime now) {
        return (root, query, cb) -> cb.greaterThanOrEqualTo(
                cb.coalesce(root.<LocalDateTime>get("endsAt"), root.<LocalDateTime>get("startsAt")),
                now);
    }

    /** Apta para un niño de esa edad. Sin límite de edad = apta para todos. */
    public static Specification<ActivityEntity> suitableForAge(Integer ageYears) {
        if (ageYears == null) {
            return null;
        }
        return (root, query, cb) -> cb.and(
                cb.or(cb.isNull(root.get("minAgeYears")),
                        cb.lessThanOrEqualTo(root.<Integer>get("minAgeYears"), ageYears)),
                cb.or(cb.isNull(root.get("maxAgeYears")),
                        cb.greaterThanOrEqualTo(root.<Integer>get("maxAgeYears"), ageYears)));
    }

    /** De ese barrio o de toda la ciudad (sin barrio asignado). */
    public static Specification<ActivityEntity> inNeighborhoodOrCitywide(Long neighborhoodId) {
        if (neighborhoodId == null) {
            return null;
        }
        return (root, query, cb) -> cb.or(
                cb.isNull(root.get("neighborhood")),
                cb.equal(root.get("neighborhood").get("id"), neighborhoodId));
    }

    public static Specification<ActivityEntity> hasCategory(ActivityCategory category) {
        if (category == null) {
            return null;
        }
        return (root, query, cb) -> cb.equal(root.get("category"), category);
    }
}
