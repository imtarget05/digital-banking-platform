package dev.tan.banking;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;

@Service
public class AuditLogService {
    private final EntityManager entityManager;
    public AuditLogService(EntityManager entityManager) { this.entityManager = entityManager; }
    public void record(String actor, String action, String type, String id, String details) {
        entityManager.persist(new AuditLog(actor, action, type, id, details));
    }
}
