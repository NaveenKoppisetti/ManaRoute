package com.manaroute.vehicle;

import java.time.Instant;
import java.util.Objects;

import com.manaroute.driver.DriverProfile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.SourceType;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "vehicles")
public class Vehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id", nullable = false)
    private DriverProfile driver;

    @Column(name = "registration_number", nullable = false, length = 32)
    private String registrationNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type", nullable = false, length = 16)
    private VehicleType vehicleType;

    @Column(name = "passenger_capacity", nullable = false)
    private int passengerCapacity;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 16)
    private VerificationStatus verificationStatus;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @CreationTimestamp(source = SourceType.DB)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp(source = SourceType.DB)
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Vehicle() {
    }

    public Vehicle(DriverProfile driver, String normalizedRegistrationNumber, VehicleType vehicleType,
                   int passengerCapacity, VerificationStatus verificationStatus, boolean active) {
        this.driver = Objects.requireNonNull(driver);
        this.registrationNumber = Objects.requireNonNull(normalizedRegistrationNumber);
        this.vehicleType = Objects.requireNonNull(vehicleType);
        this.passengerCapacity = passengerCapacity;
        this.verificationStatus = Objects.requireNonNull(verificationStatus);
        this.active = active;
    }

    public Long getId() {
        return id;
    }

    public DriverProfile getDriver() {
        return driver;
    }

    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public VehicleType getVehicleType() {
        return vehicleType;
    }

    public int getPassengerCapacity() {
        return passengerCapacity;
    }

    public VerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
