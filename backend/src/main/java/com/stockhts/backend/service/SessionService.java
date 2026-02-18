package com.stockhts.backend.service;

import com.stockhts.backend.dto.BaseResponse;
import com.stockhts.backend.dto.session.TokenIssueMode;
import com.stockhts.backend.dto.session.TokenIssueRequest;
import com.stockhts.backend.dto.session.TokenIssueResponse;
import com.stockhts.backend.exception.ApiException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class SessionService {

    private final AtomicReference<String> currentToken = new AtomicReference<>("");
    private final AtomicReference<Instant> currentExpiry = new AtomicReference<>(Instant.EPOCH);
    private final AtomicReference<Boolean> mockInvestment = new AtomicReference<>(true);
    private final AtomicReference<String> currentAppKey = new AtomicReference<>("");
    private final AtomicReference<String> currentSecretKey = new AtomicReference<>("");

    private final KisCredentialService kisCredentialService;
    private final KisApiClient kisApiClient;
    private final AuditLogService auditLogService;

    public SessionService(
        KisCredentialService kisCredentialService,
        KisApiClient kisApiClient,
        AuditLogService auditLogService
    ) {
        this.kisCredentialService = kisCredentialService;
        this.kisApiClient = kisApiClient;
        this.auditLogService = auditLogService;
    }

    public TokenIssueResponse issue(TokenIssueRequest request) {
        TokenIssueMode mode = request.safeMode();

        String appKey;
        String secretKey;
        if (mode == TokenIssueMode.KEYCHAIN) {
            KisCredentialService.CredentialPair pair = kisCredentialService.getRequiredForIssue();
            appKey = pair.appKey();
            secretKey = pair.secretKey();
        } else {
            if (request.appKey() == null || request.appKey().isBlank()
                || request.secretKey() == null || request.secretKey().isBlank()) {
                throw new ApiException(1511, "앱 키/시크릿 키를 입력하세요.");
            }
            appKey = request.appKey().trim();
            secretKey = request.secretKey().trim();
        }

        KisApiClient.TokenResult tokenResult = kisApiClient.issueToken(appKey, secretKey, request.mockInvestment());

        currentToken.set(tokenResult.accessToken());
        currentExpiry.set(tokenResult.expiresAt());
        mockInvestment.set(request.mockInvestment());
        currentAppKey.set(appKey);
        currentSecretKey.set(secretKey);

        auditLogService.log("SESSION", "ISSUE", "mode=" + mode + ",mock=" + request.mockInvestment());

        return new TokenIssueResponse(
            0,
            "Token issued",
            tokenResult.accessToken(),
            tokenResult.tokenType(),
            tokenResult.expiresAt().toString(),
            request.mockInvestment()
        );
    }

    public BaseResponse revoke(String token) {
        if (!isTokenActive() || !currentToken.get().equals(token)) {
            throw new ApiException(8005, "Token is invalid");
        }

        String appKey = currentAppKey.get();
        String secretKey = currentSecretKey.get();
        if (appKey.isBlank() || secretKey.isBlank()) {
            throw new ApiException(8005, "세션 인증 정보가 유효하지 않습니다.");
        }

        kisApiClient.revokeToken(appKey, secretKey, token, mockInvestment.get());

        currentToken.set("");
        currentExpiry.set(Instant.EPOCH);
        currentAppKey.set("");
        currentSecretKey.set("");
        auditLogService.log("SESSION", "REVOKE", "success");
        return BaseResponse.ok("Token revoked");
    }

    public String getCurrentToken() {
        return currentToken.get();
    }

    public boolean isTokenActive() {
        return !currentToken.get().isBlank() && currentExpiry.get().isAfter(Instant.now());
    }

    public boolean isMockInvestment() {
        return mockInvestment.get();
    }

    public KisSessionContext requireSessionContext() {
        if (!isTokenActive()) {
            throw new ApiException(8005, "Token inactive. Issue token first.");
        }

        String appKey = currentAppKey.get();
        String secretKey = currentSecretKey.get();
        if (appKey.isBlank() || secretKey.isBlank()) {
            throw new ApiException(8005, "세션 인증 정보가 유효하지 않습니다.");
        }

        return new KisSessionContext(
            currentToken.get(),
            appKey,
            secretKey,
            mockInvestment.get()
        );
    }
}
