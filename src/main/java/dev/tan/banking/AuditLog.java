package dev.tan.banking;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "audit_logs", indexes = @Index(name = "audit_actor_time_idx", columnList = "actor_subject,occurred_at"))
public class AuditLog {
    @Id @Column(length = 36) public String id;
    @Column(nullable = false, length = 255) public String actorSubject;
    @Column(nullable = false, length = 80) public String action;
    @Column(nullable = false, length = 80) public String resourceType;
    @Column(nullable = false, length = 36) public String resourceId;
    @Column(nullable = false) public Instant occurredAt;
    @Column(length = 500) public String details;

    protected AuditLog() {}
    public AuditLog(String actor, String action, String resourceType, String resourceId, String details) {
        this.id = UUID.randomUUID().toString(); this.actorSubject = actor; this.action = action;
        this.resourceType = resourceType; this.resourceId = resourceId; this.details = details;
        this.occurredAt = Instant.now();
    }
}
