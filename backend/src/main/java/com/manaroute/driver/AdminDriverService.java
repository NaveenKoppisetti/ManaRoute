package com.manaroute.driver;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.manaroute.admin.AdminInput;
import com.manaroute.admin.AdminPage;
import com.manaroute.audit.AuditSnapshots.DriverApproval;
import com.manaroute.audit.AuditWriter;
import com.manaroute.common.api.ApiFailure;
import com.manaroute.common.persistence.PostgresLockTimeout;
import com.manaroute.driver.DriverManagementDtos.DriverResponse;
import com.manaroute.user.UserAccount;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class AdminDriverService {

    private final DriverProfileRepository drivers;
    private final PostgresLockTimeout lockTimeout;
    private final AuditWriter audit;
    private final EntityManager entities;

    AdminDriverService(DriverProfileRepository drivers, PostgresLockTimeout lockTimeout,
                       AuditWriter audit, EntityManager entities) {
        this.drivers = drivers;
        this.lockTimeout = lockTimeout;
        this.audit = audit;
        this.entities = entities;
    }

    @Transactional(readOnly = true)
    AdminPage<DriverResponse> list(ApprovalStatus status, Pageable page) {
        return AdminPage.from(drivers.findByApprovalStatus(status, page), DriverResponse::from);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    DriverResponse review(long actorId, long driverId, ApprovalStatus requested, String reason, long revision) {
        lockTimeout.applyToCurrentTransaction();
        DriverProfile driver = drivers.findByIdForUpdate(driverId).orElseThrow(ApiFailure::notFound);
        AdminInput.requireCurrentRevision(revision, driver.getRevision());
        if (driver.getApprovalStatus() == requested) {
            return DriverResponse.from(driver);
        }
        if (!driver.permitsApprovalChange(requested)) {
            throw new ApiFailure(HttpStatus.CONFLICT, "INVALID_DRIVER_APPROVAL_TRANSITION");
        }

        var before = DriverApproval.from(driver);
        driver.applyApproval(requested, entities.getReference(UserAccount.class, actorId),
                Instant.now().truncatedTo(ChronoUnit.MICROS));
        drivers.flush();
        audit.driverApprovalChanged(actorId, driverId, before, DriverApproval.from(driver), reason);
        return DriverResponse.from(driver);
    }
}
