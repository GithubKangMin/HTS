package com.stockhts.backend.controller;

import com.stockhts.backend.dto.BaseResponse;
import com.stockhts.backend.dto.credential.CredentialSaveRequest;
import com.stockhts.backend.dto.credential.CredentialStatusResponse;
import com.stockhts.backend.service.KisCredentialService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credentials/kis")
public class CredentialController {

    private final KisCredentialService credentialService;

    public CredentialController(KisCredentialService credentialService) {
        this.credentialService = credentialService;
    }

    @GetMapping("/status")
    public CredentialStatusResponse status() {
        return credentialService.status();
    }

    @PostMapping("/save")
    public BaseResponse save(@Valid @RequestBody CredentialSaveRequest request) {
        return credentialService.save(request);
    }

    @DeleteMapping
    public BaseResponse delete() {
        return credentialService.delete();
    }
}
