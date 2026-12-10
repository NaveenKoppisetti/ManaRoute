package com.manaroute.audit;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import com.manaroute.driver.ApprovalStatus;
import com.manaroute.driver.DriverProfile;
import com.manaroute.vehicle.Vehicle;
import com.manaroute.vehicle.VerificationStatus;

public final class AuditSnapshots {

    private AuditSnapshots() {
    }

    public record DriverApproval(ApprovalStatus approvalStatus, boolean available, Long approvedByUserId,
                                 Instant approvedAt, long revision) {

        public DriverApproval {
            Objects.requireNonNull(approvalStatus);
            if (revision < 0 || (approvedByUserId != null && approvedByUserId <= 0)) {
                throw new IllegalArgumentException("Invalid driver approval snapshot.");
            }
        }

        public static DriverApproval from(DriverProfile profile) {
            var approver = profile.getApprovedBy();
            return new DriverApproval(profile.getApprovalStatus(), profile.isAvailable(),
                    approver == null ? null : approver.getId(), profile.getApprovedAt(), profile.getRevision());
        }

        Map<String, Object> fields() {
            Map<String, Object> values = new LinkedHashMap<>();
            values.put("approvalStatus", approvalStatus.name());
            values.put("available", available);
            values.put("approvedByUserId", approvedByUserId == null ? null : approvedByUserId.toString());
            values.put("approvedAt", approvedAt == null ? null : approvedAt.toString());
            return values;
        }
    }

    public record VehicleAdministration(VerificationStatus verificationStatus, int passengerCapacity,
                                        boolean active, boolean administrativeHold, long revision) {

        public VehicleAdministration {
            Objects.requireNonNull(verificationStatus);
            if (revision < 0 || passengerCapacity <= 0) {
                throw new IllegalArgumentException("Invalid vehicle administration snapshot.");
            }
        }

        public static VehicleAdministration from(Vehicle vehicle) {
            return new VehicleAdministration(vehicle.getVerificationStatus(), vehicle.getPassengerCapacity(),
                    vehicle.isActive(), vehicle.hasAdministrativeHold(), vehicle.getRevision());
        }

        Map<String, Object> fields() {
            return Map.of("verificationStatus", verificationStatus.name(), "passengerCapacity", passengerCapacity,
                    "active", active, "administrativeHold", administrativeHold);
        }
    }
}
