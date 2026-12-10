package com.manaroute.audit;

import java.util.Map;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class AuditLogRepositoryTest {

    @Test
    void persistsANewRecordAndRejectsARecordWithAnExistingIdentity() {
        var entities = mock(EntityManager.class);
        var repository = new AuditLogRepository(entities);
        var event = new AuditLog(1, AuditLog.Action.DRIVER_APPROVAL_CHANGED, AuditLog.EntityType.DRIVER_PROFILE,
                2, Map.of("fixture", true));

        repository.insert(event);
        verify(entities).persist(event);
        ReflectionTestUtils.setField(event, "id", 3L);
        assertThatThrownBy(() -> repository.insert(event)).isInstanceOf(IllegalArgumentException.class);
        verifyNoMoreInteractions(entities);
    }
}
