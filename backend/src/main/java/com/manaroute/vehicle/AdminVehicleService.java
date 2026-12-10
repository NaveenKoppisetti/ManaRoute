package com.manaroute.vehicle;

import java.util.Objects;

import com.manaroute.admin.AdminInput;
import com.manaroute.admin.AdminPage;
import com.manaroute.audit.AuditSnapshots.VehicleAdministration;
import com.manaroute.audit.AuditWriter;
import com.manaroute.common.api.ApiFailure;
import com.manaroute.common.persistence.PostgresLockTimeout;
import com.manaroute.driver.DriverProfileRepository;
import com.manaroute.vehicle.VehicleManagementDtos.VehicleResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class AdminVehicleService {

    private final DriverProfileRepository drivers;
    private final VehicleRepository vehicles;
    private final PostgresLockTimeout lockTimeout;
    private final AuditWriter audit;

    AdminVehicleService(DriverProfileRepository drivers, VehicleRepository vehicles,
                        PostgresLockTimeout lockTimeout, AuditWriter audit) {
        this.drivers = drivers;
        this.vehicles = vehicles;
        this.lockTimeout = lockTimeout;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    AdminPage<VehicleResponse> list(Long driverId, VerificationStatus verification, Pageable pageable) {
        Page<Vehicle> page;
        if (driverId == null) {
            page = verification == null ? vehicles.findAll(pageable)
                    : vehicles.findByVerificationStatus(verification, pageable);
        } else {
            page = verification == null ? vehicles.findByDriver_Id(driverId, pageable)
                    : vehicles.findByDriver_IdAndVerificationStatus(driverId, verification, pageable);
        }
        return AdminPage.from(page, VehicleResponse::from);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    VehicleResponse review(long actorId, long vehicleId, Review review) {
        lockTimeout.applyToCurrentTransaction();
        Long driverId = vehicles.findDriverId(vehicleId).orElseThrow(ApiFailure::notFound);
        drivers.findByIdForUpdate(driverId).orElseThrow(ApiFailure::notFound);
        var vehicle = vehicles.findOwnedForUpdate(vehicleId, driverId).orElseThrow(ApiFailure::notFound);
        AdminInput.requireCurrentRevision(review.expectedRevision(), vehicle.getRevision());

        var status = Objects.requireNonNullElse(review.status(), vehicle.getVerificationStatus());
        if (!vehicle.permitsVerification(status)) {
            throw new ApiFailure(HttpStatus.CONFLICT, "INVALID_VEHICLE_VERIFICATION_TRANSITION");
        }
        int capacity = Objects.requireNonNullElse(review.capacity(), vehicle.getPassengerCapacity());
        boolean hold = Objects.requireNonNullElse(review.hold(), vehicle.hasAdministrativeHold());
        var before = VehicleAdministration.from(vehicle);
        if (vehicle.applyAdministration(status, capacity, hold)) {
            vehicles.flush();
            audit.vehicleAdministrationChanged(actorId, vehicleId, before, VehicleAdministration.from(vehicle),
                    review.reason());
        }
        return VehicleResponse.from(vehicle);
    }

    record Review(VerificationStatus status, Integer capacity, Boolean hold, String reason, long expectedRevision) {
    }
}
