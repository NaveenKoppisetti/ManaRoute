package com.manaroute.vehicle;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

final class VehicleManagementDtos {

    private VehicleManagementDtos() {
    }

    record CreateRequest(@NotNull String registrationNumber, @NotNull @Positive Integer passengerCapacity) {
    }

    static final class PatchRequest {

        @JsonSetter(nulls = Nulls.FAIL)
        private String registrationNumber;

        @Positive
        @JsonSetter(nulls = Nulls.FAIL)
        private Integer passengerCapacity;

        @JsonSetter(nulls = Nulls.FAIL)
        private Boolean active;

        String registrationNumber() {
            return registrationNumber;
        }

        Integer passengerCapacity() {
            return passengerCapacity;
        }

        Boolean active() {
            return active;
        }

        boolean suppliesMaterialFields() {
            return registrationNumber != null || passengerCapacity != null;
        }
    }

    record VehicleResponse(String vehicleId, String driverId, String registrationNumber, int passengerCapacity,
                           VerificationStatus verificationStatus, boolean active, boolean administrativeHold,
                           String revision) {

        static VehicleResponse from(Vehicle vehicle) {
            return new VehicleResponse(vehicle.getId().toString(), vehicle.getDriver().getId().toString(),
                    vehicle.getRegistrationNumber(), vehicle.getPassengerCapacity(), vehicle.getVerificationStatus(),
                    vehicle.isActive(), vehicle.hasAdministrativeHold(), Long.toString(vehicle.getRevision()));
        }
    }
}
