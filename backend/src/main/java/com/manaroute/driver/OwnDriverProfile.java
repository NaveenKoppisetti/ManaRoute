package com.manaroute.driver;

import com.manaroute.common.api.ApiFailure;
import com.manaroute.common.persistence.PostgresLockTimeout;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OwnDriverProfile {

    private final DriverProfileRepository profiles;
    private final PostgresLockTimeout lockTimeout;

    OwnDriverProfile(DriverProfileRepository profiles, PostgresLockTimeout lockTimeout) {
        this.profiles = profiles;
        this.lockTimeout = lockTimeout;
    }

    public DriverProfile get(long userId) {
        return profiles.findByUser_Id(userId).orElseThrow(ApiFailure::notFound);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public DriverProfile lock(long userId) {
        lockTimeout.applyToCurrentTransaction();
        return profiles.findByUserIdForUpdate(userId).orElseThrow(ApiFailure::notFound);
    }
}
