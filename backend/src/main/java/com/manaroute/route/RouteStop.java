package com.manaroute.route;

import java.math.BigDecimal;
import java.util.Objects;

import com.manaroute.common.persistence.CatalogValues;
import com.manaroute.location.Location;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "route_stops")
public class RouteStop {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false, updatable = false)
    private Route route;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "location_id", nullable = false, updatable = false)
    private Location location;

    @Column(name = "stop_sequence", nullable = false, updatable = false)
    private int stopSequence;

    @Column(name = "distance_from_origin_km", precision = 9, scale = 3, updatable = false)
    private BigDecimal distanceFromOriginKm;

    @Column(name = "travel_offset_minutes", nullable = false, updatable = false)
    private int travelOffsetMinutes;

    protected RouteStop() {
    }

    public RouteStop(Route route, Location location, int stopSequence, BigDecimal distanceFromOriginKm,
                     int travelOffsetMinutes) {
        if (stopSequence < 0 || travelOffsetMinutes < 0) {
            throw new IllegalArgumentException("Stop sequence and travel offset must be nonnegative.");
        }
        if (stopSequence == 0 && (travelOffsetMinutes != 0
                || (distanceFromOriginKm != null && distanceFromOriginKm.signum() != 0))) {
            throw new IllegalArgumentException("The origin must have zero offset and zero distance when supplied.");
        }
        this.route = Objects.requireNonNull(route);
        this.location = Objects.requireNonNull(location);
        this.stopSequence = stopSequence;
        this.distanceFromOriginKm = CatalogValues.distance(distanceFromOriginKm);
        this.travelOffsetMinutes = travelOffsetMinutes;
    }

    public Long getId() {
        return id;
    }

    public Route getRoute() {
        return route;
    }

    public Location getLocation() {
        return location;
    }

    public int getStopSequence() {
        return stopSequence;
    }

    public BigDecimal getDistanceFromOriginKm() {
        return distanceFromOriginKm;
    }

    public int getTravelOffsetMinutes() {
        return travelOffsetMinutes;
    }
}
