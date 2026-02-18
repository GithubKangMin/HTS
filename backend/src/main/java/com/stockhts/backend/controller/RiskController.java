package com.stockhts.backend.controller;

import com.stockhts.backend.dto.risk.RiskPolicyRequest;
import com.stockhts.backend.dto.risk.RiskPolicyResponse;
import com.stockhts.backend.service.RiskPolicyService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/risk/policy")
public class RiskController {

    private final RiskPolicyService riskPolicyService;

    public RiskController(RiskPolicyService riskPolicyService) {
        this.riskPolicyService = riskPolicyService;
    }

    @GetMapping
    public RiskPolicyResponse get() {
        return riskPolicyService.get();
    }

    @PutMapping
    public RiskPolicyResponse update(@Valid @RequestBody RiskPolicyRequest request) {
        return riskPolicyService.update(request);
    }
}
