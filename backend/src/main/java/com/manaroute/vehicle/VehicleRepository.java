package com.manaroute.vehicle;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface VehicleRepository extends Repository<Vehicle, Long> {

    Vehicle save(Vehicle vehicle);

    Optional<Vehicle> findById(Long id);

    Optional<Vehicle> findByRegistrationNumber(String normalizedRegistrationNumber);

    List<Vehicle> findAllByDriver_IdOrderByIdAsc(Long driverId);

    /** Call within the owning transaction, after any required driver profile locks. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select vehicle from Vehicle vehicle where vehicle.id = :id")
    Optional<Vehicle> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select vehicle from Vehicle vehicle where vehicle.id = :id and vehicle.driver.id = :driverId")
    Optional<Vehicle> findOwnedForUpdate(@Param("id") long id, @Param("driverId") long driverId);

    @Query("select vehicle.driver.id from Vehicle vehicle where vehicle.id = :id")
    Optional<Long> findDriverId(@Param("id") long id);

    Page<Vehicle> findAll(Pageable pageable);

    Page<Vehicle> findByDriver_Id(Long driverId, Pageable pageable);

    Page<Vehicle> findByVerificationStatus(VerificationStatus verification, Pageable pageable);

    Page<Vehicle> findByDriver_IdAndVerificationStatus(Long driverId, VerificationStatus verification,
                                                       Pageable pageable);

    void flush();
}
