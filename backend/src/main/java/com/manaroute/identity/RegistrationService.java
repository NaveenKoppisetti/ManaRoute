package com.manaroute.identity;

import com.manaroute.common.api.ApiFailure;
import com.manaroute.driver.ApprovalStatus;
import com.manaroute.driver.DriverProfile;
import com.manaroute.driver.DriverProfileRepository;
import com.manaroute.user.UserAccount;
import com.manaroute.user.UserAccountRepository;
import com.manaroute.user.UserRole;
import com.manaroute.vehicle.Vehicle;
import com.manaroute.vehicle.VehicleRepository;
import com.manaroute.vehicle.VehicleType;
import com.manaroute.vehicle.VerificationStatus;
import com.manaroute.identity.IdentityDtos.DriverRegistrationRequest;
import com.manaroute.identity.IdentityDtos.DriverRegistrationResponse;
import com.manaroute.identity.IdentityDtos.DriverResponse;
import com.manaroute.identity.IdentityDtos.PassengerRegistrationRequest;
import com.manaroute.identity.IdentityDtos.UserResponse;
import com.manaroute.identity.IdentityDtos.VehicleResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class RegistrationService {

    private final UserAccountRepository users;
    private final DriverProfileRepository drivers;
    private final VehicleRepository vehicles;
    private final IdentityInput input;
    private final PasswordEncoder passwords;

    RegistrationService(UserAccountRepository users, DriverProfileRepository drivers, VehicleRepository vehicles,
                        IdentityInput input, PasswordEncoder passwords) {
        this.users = users;
        this.drivers = drivers;
        this.vehicles = vehicles;
        this.input = input;
        this.passwords = passwords;
    }

    @Transactional
    public UserResponse passenger(PassengerRegistrationRequest request, String normalizedEmail) {
        return UserResponse.from(createAccount(request.fullName(), normalizedEmail, request.password(), request.phone(),
                UserRole.PASSENGER));
    }

    @Transactional
    public DriverRegistrationResponse driver(DriverRegistrationRequest request, String normalizedEmail) {
        var submittedVehicle = request.vehicle();
        if (submittedVehicle == null || submittedVehicle.passengerCapacity() == null
                || submittedVehicle.passengerCapacity() <= 0) {
            throw ApiFailure.validation();
        }
        String registration = input.registrationNumber(submittedVehicle.registrationNumber());
        var account = createAccount(request.fullName(), normalizedEmail, request.password(), request.phone(),
                UserRole.DRIVER);
        var driver = drivers.save(new DriverProfile(account, ApprovalStatus.PENDING, false, null, null));
        var vehicle = vehicles.save(new Vehicle(driver, registration, VehicleType.AUTO,
                submittedVehicle.passengerCapacity(), VerificationStatus.PENDING, true));
        return new DriverRegistrationResponse(UserResponse.from(account), DriverResponse.from(driver),
                VehicleResponse.from(vehicle));
    }

    private UserAccount createAccount(String fullName, String email, String password, String phone, UserRole role) {
        IdentityInput.fullName(fullName);
        IdentityInput.phone(phone);
        IdentityInput.password(password);
        return users.save(new UserAccount(fullName, email, passwords.encode(password), phone, role, true));
    }
}
