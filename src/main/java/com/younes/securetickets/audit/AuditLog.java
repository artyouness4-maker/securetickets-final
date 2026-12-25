package com.younes.securetickets.audit;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "audit_logs")
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String action;
    private String actor;
    private String target;
    private Instant createdAt;

    protected AuditLog() {
        // requis par JPA
    }

    AuditLog(String action, String actor, String target) {
        this.action = action;
        this.actor = actor;
        this.target = target;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getAction() { return action; }
    public String getActor() { return actor; }
    public String getTarget() { return target; }
    public Instant getCreatedAt() { return createdAt; }
}
