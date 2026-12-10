package com.manaroute.route;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

import com.manaroute.common.persistence.CatalogValues;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

@Entity
@Table(name = "routes")
public class Route {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "route_code", nullable = false, length = 32, updatable = false)
    private String routeCode;

    @Column(name = "version", nullable = false, updatable = false)
    private int version;

    @Column(name = "route_name", nullable = false, length = 120, updatable = false)
    private String routeName;

    @Enumerated(EnumType.STRING)
    @Column(name = "route_type", nullable = false, length = 16, updatable = false)
    private RouteType routeType;

    @Column(name = "estimated_distance_km", precision = 9, scale = 3, updatable = false)
    private BigDecimal estimatedDistanceKm;

    @Column(name = "estimated_duration_minutes", updatable = false)
    private Integer estimatedDurationMinutes;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "is_demo", nullable = false, updatable = false)
    private boolean demo;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected Route() {
    }

    public Route(String code, int version, String name, RouteType type, BigDecimal estimatedDistanceKm,
                 Integer estimatedDurationMinutes, boolean active, boolean demo) {
        if (version < 1) {
            throw new IllegalArgumentException("Route version must be positive.");
        }
        if (estimatedDistanceKm != null && estimatedDistanceKm.signum() <= 0) {
            throw new IllegalArgumentException("Estimated distance must be positive.");
        }
        if (estimatedDurationMinutes != null && estimatedDurationMinutes <= 0) {
            throw new IllegalArgumentException("Estimated duration must be positive.");
        }
        this.routeCode = CatalogValues.canonicalCode(code);
        this.version = version;
        this.routeName = CatalogValues.requiredText(name, "route name");
        this.routeType = Objects.requireNonNull(type);
        this.estimatedDistanceKm = CatalogValues.distance(estimatedDistanceKm);
        this.estimatedDurationMinutes = estimatedDurationMinutes;
        this.active = active;
        this.demo = demo;
    }

    public Long getId() {
        return id;
    }

    public String getRouteCode() {
        return routeCode;
    }

    public int getVersion() {
        return version;
    }

    public String getRouteName() {
        return routeName;
    }

    public RouteType getRouteType() {
        return routeType;
    }

    public BigDecimal getEstimatedDistanceKm() {
        return estimatedDistanceKm;
    }

    public Integer getEstimatedDurationMinutes() {
        return estimatedDurationMinutes;
    }

    public boolean isActive() {
        return active;
    }

    void retire() {
        active = false;
    }

    public boolean isDemo() {
        return demo;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
