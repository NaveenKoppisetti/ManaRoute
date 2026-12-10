package com.manaroute.audit;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.manaroute.audit.AuditLog.Action;
import com.manaroute.audit.AuditLog.EntityType;
import com.manaroute.audit.AuditSnapshots.DriverApproval;
import com.manaroute.audit.AuditSnapshots.VehicleAdministration;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Appends audit events inside the transaction that owns the change.
 * Callers authorize the current administrator, resolve and lock the target, and supply trusted snapshots.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class AuditWriter {

    private final AuditLogRepository logs;

    AuditWriter(AuditLogRepository logs) {
        this.logs = logs;
    }

    public void driverApprovalChanged(long actorUserId, long driverId, DriverApproval before, DriverApproval after,
                                      String reason) {
        if (before.approvalStatus() == after.approvalStatus()) {
            throw new IllegalArgumentException("A driver approval event requires a status change.");
        }
        append(actorUserId, Action.DRIVER_APPROVAL_CHANGED, EntityType.DRIVER_PROFILE, driverId,
                before.fields(), after.fields(), before.revision(), after.revision(), reason);
    }

    public void vehicleAdministrationChanged(long actorUserId, long vehicleId, VehicleAdministration before,
                                              VehicleAdministration after, String reason) {
        append(actorUserId, Action.VEHICLE_ADMINISTRATION_CHANGED, EntityType.VEHICLE, vehicleId,
                before.fields(), after.fields(), before.revision(), after.revision(), reason);
    }

    private void append(long actorUserId, Action action, EntityType entityType, long entityId,
                        Map<String, Object> before, Map<String, Object> after,
                        long previousRevision, long resultingRevision, String reason) {
        if (actorUserId <= 0 || entityId <= 0) {
            throw new IllegalArgumentException("Audit actor and target IDs must be positive.");
        }
        if (before.equals(after) || resultingRevision == 0 || previousRevision != resultingRevision - 1) {
            throw new IllegalArgumentException("An audit event requires an effective change and one revision increment.");
        }
        if (!AuditReason.isValid(reason)) {
            throw new IllegalArgumentException("An audit reason must be valid nonblank text of up to 300 characters.");
        }
        logs.insert(new AuditLog(actorUserId, action, entityType, entityId, Map.of(
                "before", withRevision(before, previousRevision),
                "after", withRevision(after, resultingRevision),
                "reason", reason)));
    }

    private static Map<String, Object> withRevision(Map<String, Object> fields, long revision) {
        Map<String, Object> snapshot = new LinkedHashMap<>(fields);
        snapshot.put("revision", Long.toString(revision));
        return Collections.unmodifiableMap(snapshot);
    }
}
