package com.manaroute.driver;

import com.manaroute.user.UserAccount;
import com.manaroute.user.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DriverProfileRevisionTest {

    @Test
    void incrementsOnlyForEffectiveChangesIncludingChangesThatRestoreAnEarlierValue() {
        var profile = profile(ApprovalStatus.APPROVED);
        profile.changeAvailability(false);
        assertThat(profile.getRevision()).isZero();

        profile.changeAvailability(true);
        profile.changeAvailability(true);
        assertThat(profile.isAvailable()).isTrue();
        assertThat(profile.getRevision()).isEqualTo(1);

        profile.changeAvailability(false);
        assertThat(profile.isAvailable()).isFalse();
        assertThat(profile.getRevision()).isEqualTo(2);
    }

    @Test
    void rejectsUnavailableRevisionIncrementBeforeChangingStateAtTheBigintLimit() {
        var profile = profile(ApprovalStatus.APPROVED);
        ReflectionTestUtils.setField(profile, "revision", Long.MAX_VALUE);
        profile.changeAvailability(false);
        assertThatThrownBy(() -> profile.changeAvailability(true)).isInstanceOf(ArithmeticException.class);
        assertThat(profile.getRevision()).isEqualTo(Long.MAX_VALUE);
        assertThat(profile.isAvailable()).isFalse();
    }

    @Test
    void enablingAvailabilityRequiresApproval() {
        var profile = profile(ApprovalStatus.PENDING);
        assertThatThrownBy(() -> profile.changeAvailability(true)).isInstanceOf(IllegalStateException.class);
        assertThat(profile.getRevision()).isZero();
        assertThat(profile.isAvailable()).isFalse();
    }

    private static DriverProfile profile(ApprovalStatus status) {
        var user = new UserAccount("Fixture Driver", "revision@example.test", "fixture-only", null,
                UserRole.DRIVER, true);
        return new DriverProfile(user, status, false, null, null);
    }
}
