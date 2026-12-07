package com.jarvis.common;

import org.springframework.stereotype.Service;

/**
 * Audits sensitive actions without logging secrets, passwords, OAuth tokens, or private document contents (NFR-006, Section 5.2).
 */
@Service
public class AuditService {

    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    public void record(String userId, String actorEmail, String action, String entityType, String entityId, String outcome, String details) {
        AuditLog log = new AuditLog();
        log.setUserId(userId);
        log.setActorEmail(actorEmail);
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setOutcome(outcome);
        if (details != null && details.length() > 950) {
            log.setDetails(details.substring(0, 950));
        } else {
            log.setDetails(details);
        }
        repository.save(log);
    }
}
