package com.manaroute.vehicle;

import com.manaroute.driver.ApprovalStatus;
import com.manaroute.driver.DriverProfile;
import com.manaroute.user.UserAccount;
import com.manaroute.user.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VehicleOwnerEditTest {

    @Test
    void combinedEditAdvancesOnceAndARepeatLeavesTheNewStateUntouched() {
        Vehicle vehicle = vehicle();
        assertThat(vehicle.editByOwner("OWNER-EDITED", 4, false)).isTrue();
        assertThat(vehicle.editByOwner("OWNER-EDITED", 4, false)).isFalse();
        assertThat(vehicle.getRegistrationNumber()).isEqualTo("OWNER-EDITED");
        assertThat(vehicle.getPassengerCapacity()).isEqualTo(4);
        assertThat(vehicle.isActive()).isFalse();
        assertThat(vehicle.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThat(vehicle.hasAdministrativeHold()).isTrue();
        assertThat(vehicle.getRevision()).isEqualTo(1);
    }

    @Test
    void revisionExhaustionFailsBeforeChangingAnyField() {
        Vehicle vehicle = vehicle();
        ReflectionTestUtils.setField(vehicle, "revision", Long.MAX_VALUE);
        assertThat(vehicle.editByOwner("OWNER-ORIGINAL", 3, true)).isFalse();

        assertThatThrownBy(() -> vehicle.editByOwner("OWNER-EDITED", 4, false))
                .isInstanceOf(ArithmeticException.class);
        assertThat(vehicle.getRegistrationNumber()).isEqualTo("OWNER-ORIGINAL");
        assertThat(vehicle.getPassengerCapacity()).isEqualTo(3);
        assertThat(vehicle.isActive()).isTrue();
        assertThat(vehicle.getVerificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
        assertThat(vehicle.hasAdministrativeHold()).isTrue();
        assertThat(vehicle.getRevision()).isEqualTo(Long.MAX_VALUE);
    }

    private static Vehicle vehicle() {
        var user = new UserAccount("Fictional driver", "owner-edit@example.test", "fixture-only", null,
                UserRole.DRIVER, true);
        var driver = new DriverProfile(user, ApprovalStatus.PENDING, false, null, null);
        var vehicle = new Vehicle(driver, "OWNER-ORIGINAL", VehicleType.AUTO, 3, VerificationStatus.VERIFIED, true);
        ReflectionTestUtils.setField(vehicle, "hasAdministrativeHold", true);
        return vehicle;
    }
}
