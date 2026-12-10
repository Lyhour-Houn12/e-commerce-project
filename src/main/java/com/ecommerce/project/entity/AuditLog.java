package com.ecommerce.project.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** One recorded change. Only ever inserted, never updated or deleted. */
@Entity
@Table(name = "audit_logs")
@Getter
@Setter
@NoArgsConstructor
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDateTime occurredAt;

    private Long actorId;
    @Column(length = 50)
    private String actorUsername;

    /** e.g. CREATE, UPDATE, DEACTIVATE, STATUS_CHANGE. */
    @Column(nullable = false, length = 40)
    private String action;

    /** e.g. PRODUCT, CATEGORY, ORDER, USER. */
    @Column(nullable = false, length = 40)
    private String entityType;

    @Column(length = 64)
    private String entityId;

    private String summary;

    @Column(columnDefinition = "text")
    private String beforeJson;

    @Column(columnDefinition = "text")
    private String afterJson;

    @Column(length = 64)
    private String ipAddress;
}
