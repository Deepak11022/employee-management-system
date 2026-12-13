package com.ems.common.audit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Writes audit records. Uses its own transaction scope where possible so auditing never breaks business flow. */
@Service
public class AuditService {

    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Long actorUserId, String action, String entityType, Long entityId, String details) {
        AuditLog log = new AuditLog();
        log.setActorUserId(actorUserId);
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        // Never log secrets; callers must not pass passwords/tokens. Truncate defensively.
        if (details != null && details.length() > 1900) {
            details = details.substring(0, 1900);
        }
        log.setDetails(details);
        repository.save(log);
    }
}
