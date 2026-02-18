package com.stockhts.backend.service;

import com.stockhts.backend.dto.risk.RiskPolicyRequest;
import com.stockhts.backend.dto.risk.RiskPolicyResponse;
import com.stockhts.backend.entity.RiskPolicyEntity;
import com.stockhts.backend.repository.RiskPolicyRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RiskPolicyService {

    private final RiskPolicyRepository riskPolicyRepository;
    private final AuditLogService auditLogService;

    public RiskPolicyService(RiskPolicyRepository riskPolicyRepository, AuditLogService auditLogService) {
        this.riskPolicyRepository = riskPolicyRepository;
        this.auditLogService = auditLogService;
    }

    @PostConstruct
    public void initDefaultPolicy() {
        if (riskPolicyRepository.count() > 0) {
            return;
        }
        RiskPolicyEntity policy = new RiskPolicyEntity();
        policy.setMaxOrderAmount(20_000_000d);
        policy.setMaxDailyLossPct(1.5d);
        policy.setMaxPositionPct(10d);
        policy.setRequireConfirm(true);
        policy.setKillSwitch(false);
        riskPolicyRepository.save(policy);
    }

    public RiskPolicyEntity load() {
        return riskPolicyRepository.findAll().stream().findFirst().orElseThrow();
    }

    public RiskPolicyResponse get() {
        RiskPolicyEntity p = load();
        return new RiskPolicyResponse(0, "OK", p.getMaxOrderAmount(), p.getMaxDailyLossPct(), p.getMaxPositionPct(), p.isRequireConfirm(), p.isKillSwitch());
    }

    @Transactional
    public RiskPolicyResponse update(RiskPolicyRequest request) {
        RiskPolicyEntity p = load();
        p.setMaxOrderAmount(request.maxOrderAmount());
        p.setMaxDailyLossPct(request.maxDailyLossPct());
        p.setMaxPositionPct(request.maxPositionPct());
        p.setRequireConfirm(request.requireConfirm());
        p.setKillSwitch(request.killSwitch());
        riskPolicyRepository.save(p);
        auditLogService.log("RISK", "UPDATE", "updated");
        return new RiskPolicyResponse(0, "Updated", p.getMaxOrderAmount(), p.getMaxDailyLossPct(), p.getMaxPositionPct(), p.isRequireConfirm(), p.isKillSwitch());
    }
}
