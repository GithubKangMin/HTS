package com.stockhts.backend.service;

import com.stockhts.backend.dto.layout.LayoutProfileRequest;
import com.stockhts.backend.dto.layout.LayoutProfileResponse;
import com.stockhts.backend.entity.LayoutProfileEntity;
import com.stockhts.backend.repository.LayoutProfileRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class LayoutService {

    private final LayoutProfileRepository layoutProfileRepository;
    private final AuditLogService auditLogService;

    public LayoutService(LayoutProfileRepository layoutProfileRepository, AuditLogService auditLogService) {
        this.layoutProfileRepository = layoutProfileRepository;
        this.auditLogService = auditLogService;
    }

    public LayoutProfileResponse upsert(LayoutProfileRequest request) {
        LayoutProfileEntity profile = layoutProfileRepository.findByProfileName(request.profileName()).orElseGet(LayoutProfileEntity::new);
        profile.setProfileName(request.profileName());
        profile.setLayoutJson(request.layoutJson());
        profile.setUpdatedAt(Instant.now());
        layoutProfileRepository.save(profile);
        auditLogService.log("LAYOUT", "UPSERT", request.profileName());
        return new LayoutProfileResponse(0, "Saved", profile.getProfileName(), profile.getLayoutJson());
    }
}
