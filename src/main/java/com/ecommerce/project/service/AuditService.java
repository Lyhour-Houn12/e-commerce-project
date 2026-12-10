package com.ecommerce.project.service;

import com.ecommerce.project.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;

public interface AuditService {

    /**
     * Records a change in the current transaction, so the log entry is saved only if the
     * change itself is saved. before/after are serialized to JSON (pass DTOs, not entities).
     */
    void record(String action, String entityType, Object entityId, String summary, Object before, Object after);

    Page<AuditLog> search(String entityType, String entityId, Long actorId,
                          LocalDateTime from, LocalDateTime to, Pageable pageable);
}
