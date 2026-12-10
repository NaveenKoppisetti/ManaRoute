package com.manaroute.driver;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface DriverProfileRepository extends Repository<DriverProfile, Long> {

    DriverProfile save(DriverProfile profile);

    Optional<DriverProfile> findById(Long id);

    Optional<DriverProfile> findByUser_Id(Long userId);

    /** Call within the owning transaction and acquire profile locks before vehicle locks. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select profile from DriverProfile profile where profile.id = :id")
    Optional<DriverProfile> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select profile from DriverProfile profile where profile.user.id = :userId")
    Optional<DriverProfile> findByUserIdForUpdate(@Param("userId") long userId);

    Page<DriverProfile> findByApprovalStatus(ApprovalStatus approvalStatus, Pageable pageable);

    void flush();
}
