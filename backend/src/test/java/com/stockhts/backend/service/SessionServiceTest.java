package com.stockhts.backend.service;

import com.stockhts.backend.dto.session.TokenIssueMode;
import com.stockhts.backend.dto.session.TokenIssueRequest;
import com.stockhts.backend.dto.session.TokenIssueResponse;
import com.stockhts.backend.exception.ApiException;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SessionServiceTest {

    @Test
    void issue_manual_mode_uses_request_credentials_and_skips_keychain_lookup() {
        KisCredentialService credentialService = mock(KisCredentialService.class);
        KisApiClient kisApiClient = mock(KisApiClient.class);
        AuditLogService auditLogService = mock(AuditLogService.class);
        when(kisApiClient.issueToken("manual-app", "manual-secret", false))
            .thenReturn(new KisApiClient.TokenResult("token-manual", "Bearer", Instant.now().plusSeconds(3600)));
        SessionService service = new SessionService(credentialService, kisApiClient, auditLogService);

        TokenIssueResponse response = service.issue(new TokenIssueRequest(
            TokenIssueMode.MANUAL,
            "manual-app",
            "manual-secret",
            false
        ));

        assertEquals(0, response.returnCode());
        assertEquals("token-manual", response.token());
        assertFalse(response.mockInvestment());
        verify(credentialService, never()).getRequiredForIssue();
        verify(kisApiClient).issueToken("manual-app", "manual-secret", false);
        verify(auditLogService).log(eq("SESSION"), eq("ISSUE"), contains("mode=MANUAL"));
    }

    @Test
    void issue_keychain_mode_reads_from_keychain() {
        KisCredentialService credentialService = mock(KisCredentialService.class);
        KisApiClient kisApiClient = mock(KisApiClient.class);
        AuditLogService auditLogService = mock(AuditLogService.class);
        when(kisApiClient.issueToken("stored-app", "stored-secret", true))
            .thenReturn(new KisApiClient.TokenResult("token-keychain", "Bearer", Instant.now().plusSeconds(3600)));
        SessionService service = new SessionService(credentialService, kisApiClient, auditLogService);
        when(credentialService.getRequiredForIssue())
            .thenReturn(new KisCredentialService.CredentialPair("stored-app", "stored-secret"));

        TokenIssueResponse response = service.issue(new TokenIssueRequest(
            TokenIssueMode.KEYCHAIN,
            null,
            null,
            true
        ));

        assertEquals(0, response.returnCode());
        assertEquals("token-keychain", response.token());
        assertTrue(response.mockInvestment());
        verify(credentialService).getRequiredForIssue();
        verify(kisApiClient).issueToken("stored-app", "stored-secret", true);
        verify(auditLogService).log(eq("SESSION"), eq("ISSUE"), contains("mode=KEYCHAIN"));
    }

    @Test
    void issue_manual_mode_throws_1511_when_credentials_are_blank() {
        SessionService service = new SessionService(
            mock(KisCredentialService.class),
            mock(KisApiClient.class),
            mock(AuditLogService.class)
        );

        ApiException ex = assertThrows(
            ApiException.class,
            () -> service.issue(new TokenIssueRequest(TokenIssueMode.MANUAL, "", "", false))
        );

        assertEquals(1511, ex.getCode());
    }

    @Test
    void issue_keychain_mode_propagates_missing_key_error() {
        KisCredentialService credentialService = mock(KisCredentialService.class);
        when(credentialService.getRequiredForIssue()).thenThrow(new ApiException(1511, "키체인에 저장된 키가 없습니다."));
        SessionService service = new SessionService(
            credentialService,
            mock(KisApiClient.class),
            mock(AuditLogService.class)
        );

        ApiException ex = assertThrows(
            ApiException.class,
            () -> service.issue(new TokenIssueRequest(TokenIssueMode.KEYCHAIN, null, null, false))
        );

        assertEquals(1511, ex.getCode());
    }
}
