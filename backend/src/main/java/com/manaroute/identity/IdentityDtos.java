package com.manaroute.identity;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.manaroute.common.api.ApiFailure;
import com.manaroute.driver.ApprovalStatus;
import com.manaroute.driver.DriverProfile;
import com.manaroute.user.UserAccount;
import com.manaroute.user.UserRole;
import com.manaroute.vehicle.Vehicle;
import com.manaroute.vehicle.VerificationStatus;

final class IdentityDtos {

    private IdentityDtos() {
    }

    record PassengerRegistrationRequest(String fullName, String email, String password, String phone) {
        @Override
        public String toString() {
            return "PassengerRegistrationRequest";
        }
    }

    record DriverRegistrationRequest(String fullName, String email, String password, String phone,
                                     VehicleRegistrationRequest vehicle) {
        @Override
        public String toString() {
            return "DriverRegistrationRequest";
        }
    }

    record VehicleRegistrationRequest(String registrationNumber, Integer passengerCapacity) {
    }

    record LoginRequest(String email, String password) {
        @Override
        public String toString() {
            return "LoginRequest";
        }
    }

    static final class ProfilePatchRequest {

        private String fullName;
        private boolean fullNameSupplied;
        private String phone;
        private boolean phoneSupplied;

        @JsonSetter
        public void setFullName(String fullName) {
            this.fullName = fullName;
            this.fullNameSupplied = true;
        }

        @JsonSetter
        public void setPhone(String phone) {
            this.phone = phone;
            this.phoneSupplied = true;
        }

        void applyTo(UserAccount account) {
            if (!fullNameSupplied && !phoneSupplied) {
                throw ApiFailure.validation();
            }
            if (fullNameSupplied) {
                IdentityInput.fullName(fullName);
                account.rename(fullName);
            }
            if (phoneSupplied) {
                IdentityInput.phone(phone);
                account.changePhone(phone);
            }
        }
    }

    record UserResponse(String userId, String fullName, String email, String phone, UserRole role, boolean active) {
        static UserResponse from(UserAccount account) {
            return new UserResponse(account.getId().toString(), account.getFullName(), account.getEmail(),
                    account.getPhone(), account.getRole(), account.isActive());
        }
    }

    record DriverResponse(String driverId, String userId, ApprovalStatus approvalStatus, boolean available,
                          Instant approvedAt) {
        static DriverResponse from(DriverProfile profile) {
            return new DriverResponse(profile.getId().toString(), profile.getUser().getId().toString(),
                    profile.getApprovalStatus(), profile.isAvailable(), profile.getApprovedAt());
        }
    }

    record VehicleResponse(String vehicleId, String driverId, String registrationNumber, int passengerCapacity,
                           VerificationStatus verificationStatus, boolean active) {
        static VehicleResponse from(Vehicle vehicle) {
            return new VehicleResponse(vehicle.getId().toString(), vehicle.getDriver().getId().toString(),
                    vehicle.getRegistrationNumber(), vehicle.getPassengerCapacity(), vehicle.getVerificationStatus(),
                    vehicle.isActive());
        }
    }

    record DriverRegistrationResponse(UserResponse user, DriverResponse driver, VehicleResponse vehicle) {
    }

    record AuthResponse(String accessToken, String tokenType, long expiresInSeconds, String userId, String fullName,
                        UserRole role) {
        @Override
        public String toString() {
            return "AuthResponse";
        }
    }
}
