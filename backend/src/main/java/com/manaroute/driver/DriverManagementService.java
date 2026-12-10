package com.manaroute.driver;

import com.manaroute.common.api.ApiFailure;
import com.manaroute.driver.DriverManagementDtos.DriverResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class DriverManagementService {

    private final OwnDriverProfile profiles;

    DriverManagementService(OwnDriverProfile profiles) {
        this.profiles = profiles;
    }

    @Transactional(readOnly = true)
    DriverResponse profile(long userId) {
        return DriverResponse.from(profiles.get(userId));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    DriverResponse changeAvailability(long userId, boolean available) {
        DriverProfile profile = profiles.lock(userId);
        if (available && profile.getApprovalStatus() != ApprovalStatus.APPROVED) {
            throw new ApiFailure(HttpStatus.FORBIDDEN, "DRIVER_NOT_APPROVED");
        }
        profile.changeAvailability(available);
        return DriverResponse.from(profile);
    }
}
