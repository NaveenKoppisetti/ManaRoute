package com.manaroute.driver;

import java.time.Instant;

import jakarta.validation.constraints.NotNull;

final class DriverManagementDtos {

    private DriverManagementDtos() {
    }

    record AvailabilityRequest(@NotNull Boolean available) {
    }

    record DriverResponse(String driverId, String userId, ApprovalStatus approvalStatus, boolean available,
                          Instant approvedAt, String revision) {

        static DriverResponse from(DriverProfile profile) {
            return new DriverResponse(profile.getId().toString(), profile.getUser().getId().toString(),
                    profile.getApprovalStatus(), profile.isAvailable(), profile.getApprovedAt(),
                    Long.toString(profile.getRevision()));
        }
    }
}
