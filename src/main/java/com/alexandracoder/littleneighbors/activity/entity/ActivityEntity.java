package com.alexandracoder.littleneighbors.activity.entity;

import com.alexandracoder.littleneighbors.enums.ActivityCategory;
import com.alexandracoder.littleneighbors.enums.ActivityStatus;
import com.alexandracoder.littleneighbors.neighborhood.entity.NeighborhoodEntity;
import com.alexandracoder.littleneighbors.shared.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Actividad para hacer con niños (agenda). Las fechas son hora local de
 * Madrid, sin zona, igual que el resto de la app.
 */
@Entity
@Table(name = "activities")
@Getter
@Setter
@NoArgsConstructor
@lombok.experimental.SuperBuilder
public class ActivityEntity extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", length = 40)
    private ActivityCategory category;

    @Column(name = "starts_at", nullable = false)
    private LocalDateTime startsAt;

    @Column(name = "ends_at")
    private LocalDateTime endsAt;

    @Column(name = "venue_name", length = 255)
    private String venueName;

    @Column(name = "address", length = 255)
    private String address;

    // Null = actividad de toda la ciudad (no ligada a un barrio concreto).
    @ManyToOne
    @JoinColumn(name = "neighborhood_id", nullable = true)
    private NeighborhoodEntity neighborhood;

    @Column(name = "city_name", length = 100)
    private String cityName;

    @Column(name = "min_age_years")
    private Integer minAgeYears;

    @Column(name = "max_age_years")
    private Integer maxAgeYears;

    @Column(name = "price_info", length = 100)
    private String priceInfo;

    // 'MANUAL' para las que mete un admin; 'ICAL' (u otra) para las que
    // vienen de un feed externo.
    @Column(name = "source_name", nullable = false, length = 60)
    private String sourceName;

    @Column(name = "source_url", length = 2048)
    private String sourceUrl;

    // Id de la actividad en la fuente (UID del evento) para no duplicarla.
    @Column(name = "external_id", length = 255)
    private String externalId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ActivityStatus status;

    // Última vez que la sincronización vio esta actividad en la fuente.
    @Column(name = "fetched_at")
    private LocalDateTime fetchedAt;
}
