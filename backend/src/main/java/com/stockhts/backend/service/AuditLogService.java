package com.stockhts.backend.service;

import com.stockhts.backend.entity.AuditLogEntity;
import com.stockhts.backend.repository.AuditLogRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void log(String category, String action, String detail) {
        AuditLogEntity entry = new AuditLogEntity();
        entry.setCategory(category);
        entry.setAction(action);
        entry.setDetail(detail);
        entry.setCreatedAt(Instant.now());
        auditLogRepository.save(entry);
    }
}
