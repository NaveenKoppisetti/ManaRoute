package com.manaroute.location;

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
@Table(name = "locations")
public class Location {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "location_code", nullable = false, length = 32, updatable = false)
    private String locationCode;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "name_telugu", length = 120)
    private String nameTelugu;

    @Column(name = "district", nullable = false, length = 120)
    private String district;

    @Enumerated(EnumType.STRING)
    @Column(name = "location_type", nullable = false, length = 16)
    private LocationType locationType;

    @Column(name = "latitude", precision = 8, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "is_demo", nullable = false, updatable = false)
    private boolean demo;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected Location() {
    }

    public Location(String code, String name, String nameTelugu, String district, LocationType type,
                    BigDecimal latitude, BigDecimal longitude, boolean active, boolean demo) {
        this.locationCode = CatalogValues.canonicalCode(code);
        this.demo = demo;
        update(name, nameTelugu, district, type, latitude, longitude, active);
    }

    void update(String name, String nameTelugu, String district, LocationType type,
                BigDecimal latitude, BigDecimal longitude, boolean active) {
        if ((latitude == null) != (longitude == null)) {
            throw new IllegalArgumentException("Latitude and longitude must be supplied together.");
        }
        this.name = CatalogValues.requiredText(name, "location name");
        this.nameTelugu = nameTelugu == null ? null : CatalogValues.requiredText(nameTelugu, "Telugu name");
        this.district = CatalogValues.requiredText(district, "district");
        this.locationType = Objects.requireNonNull(type);
        this.latitude = CatalogValues.coordinate(latitude, BigDecimal.valueOf(90), "latitude");
        this.longitude = CatalogValues.coordinate(longitude, BigDecimal.valueOf(180), "longitude");
        this.active = active;
    }

    public Long getId() {
        return id;
    }

    public String getLocationCode() {
        return locationCode;
    }

    public String getName() {
        return name;
    }

    public String getNameTelugu() {
        return nameTelugu;
    }

    public String getDistrict() {
        return district;
    }

    public LocationType getLocationType() {
        return locationType;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isDemo() {
        return demo;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
