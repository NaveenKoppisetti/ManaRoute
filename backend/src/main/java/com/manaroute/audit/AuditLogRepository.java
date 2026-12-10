package com.manaroute.audit;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;

@Repository
class AuditLogRepository {

    private final EntityManager entityManager;

    AuditLogRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    void insert(AuditLog log) {
        if (log.id() != null) {
            throw new IllegalArgumentException("An audit event can only be inserted once.");
        }
        entityManager.persist(log);
    }
}
