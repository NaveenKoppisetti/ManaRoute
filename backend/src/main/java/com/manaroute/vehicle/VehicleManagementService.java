package com.manaroute.vehicle;

import java.util.List;
import java.util.Objects;

import com.manaroute.common.api.ApiFailure;
import com.manaroute.driver.ApprovalStatus;
import com.manaroute.driver.OwnDriverProfile;
import com.manaroute.vehicle.VehicleManagementDtos.CreateRequest;
import com.manaroute.vehicle.VehicleManagementDtos.PatchRequest;
import com.manaroute.vehicle.VehicleManagementDtos.VehicleResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class VehicleManagementService {

    private final OwnDriverProfile profiles;
    private final VehicleRepository vehicles;
    private final RegistrationNumberNormalizer registrations;

    VehicleManagementService(OwnDriverProfile profiles, VehicleRepository vehicles,
                             RegistrationNumberNormalizer registrations) {
        this.profiles = profiles;
        this.vehicles = vehicles;
        this.registrations = registrations;
    }

    @Transactional(readOnly = true)
    List<VehicleResponse> list(long userId) {
        return vehicles.findAllByDriver_IdOrderByIdAsc(profiles.get(userId).getId()).stream()
                .map(VehicleResponse::from)
                .toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    VehicleResponse create(long userId, CreateRequest request) {
        var driver = profiles.lock(userId);
        if (driver.getApprovalStatus() == ApprovalStatus.SUSPENDED) {
            throw ApiFailure.accessDenied();
        }
        String registration = registrations.normalize(request.registrationNumber());
        var vehicle = new Vehicle(driver, registration, VehicleType.AUTO, request.passengerCapacity(),
                VerificationStatus.PENDING, true);
        return VehicleResponse.from(vehicles.save(vehicle));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    VehicleResponse edit(long userId, long vehicleId, PatchRequest request) {
        if (!request.suppliesMaterialFields() && request.active() == null) {
            throw ApiFailure.validation();
        }
        var driver = profiles.lock(userId);
        Vehicle vehicle = vehicles.findOwnedForUpdate(vehicleId, driver.getId()).orElseThrow(ApiFailure::notFound);
        if (driver.getApprovalStatus() == ApprovalStatus.SUSPENDED
                && (request.suppliesMaterialFields() || !Boolean.FALSE.equals(request.active()))) {
            throw ApiFailure.accessDenied();
        }

        String registration = request.registrationNumber() == null
                ? vehicle.getRegistrationNumber() : registrations.normalize(request.registrationNumber());
        int capacity = Objects.requireNonNullElse(request.passengerCapacity(), vehicle.getPassengerCapacity());
        boolean active = Objects.requireNonNullElse(request.active(), vehicle.isActive());
        if (vehicle.editByOwner(registration, capacity, active)) {
            // Translate a non-deferred canonical uniqueness failure at the repository boundary.
            vehicles.flush();
        }
        return VehicleResponse.from(vehicle);
    }
}
