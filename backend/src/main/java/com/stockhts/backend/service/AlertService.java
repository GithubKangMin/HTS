package com.stockhts.backend.service;

import com.stockhts.backend.dto.alert.AlertResponse;
import com.stockhts.backend.entity.AlertEntity;
import com.stockhts.backend.repository.AlertRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class AlertService {

    private final AlertRepository alertRepository;
    private final AlertDispatchService alertDispatchService;
    private final AuditLogService auditLogService;

    public AlertService(
        AlertRepository alertRepository,
        AlertDispatchService alertDispatchService,
        AuditLogService auditLogService
    ) {
        this.alertRepository = alertRepository;
        this.alertDispatchService = alertDispatchService;
        this.auditLogService = auditLogService;
    }

    public void push(String channel, String level, String message) {
        AlertEntity alert = new AlertEntity();
        alert.setChannel(channel);
        alert.setLevel(level);
        alert.setMessage(message);
        alert.setCreatedAt(Instant.now());
        alertRepository.save(alert);

        // App notification is persisted; external channels are optional by env config.
        alertDispatchService.dispatch(level, message);
        auditLogService.log("ALERT", "PUSH", channel + "|" + level + "|" + message);
    }

    public List<AlertResponse> list() {
        return alertRepository.findTop500ByOrderByCreatedAtDesc().stream()
            .map(a -> new AlertResponse(a.getId(), a.getChannel(), a.getLevel(), a.getMessage(), a.getCreatedAt()))
            .toList();
    }
}
