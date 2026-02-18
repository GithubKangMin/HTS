package com.stockhts.backend.service;

import com.stockhts.backend.dto.BaseResponse;
import com.stockhts.backend.dto.credential.CredentialSaveRequest;
import com.stockhts.backend.dto.credential.CredentialStatusResponse;
import com.stockhts.backend.exception.ApiException;
import com.stockhts.backend.service.command.CommandExecutor;
import com.stockhts.backend.service.command.CommandResult;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class KisCredentialService {

    private static final String ACCOUNT_NAME = "koreainvesthts";
    private static final String APPKEY_SERVICE = "com.stockhts.kis.real.appkey";
    private static final String SECRET_SERVICE = "com.stockhts.kis.real.secretkey";
    private static final String REAL = "REAL";

    private final CommandExecutor commandExecutor;
    private final AuditLogService auditLogService;

    public KisCredentialService(CommandExecutor commandExecutor, AuditLogService auditLogService) {
        this.commandExecutor = commandExecutor;
        this.auditLogService = auditLogService;
    }

    public CredentialStatusResponse status() {
        boolean appkeyExists = hasEntry(APPKEY_SERVICE);
        boolean secretExists = hasEntry(SECRET_SERVICE);
        boolean configured = appkeyExists && secretExists;
        return new CredentialStatusResponse(configured, configured ? "KEYCHAIN" : "NONE");
    }

    public BaseResponse save(CredentialSaveRequest request) {
        if (!REAL.equalsIgnoreCase(request.environment())) {
            throw new ApiException(1517, "지원되지 않는 환경입니다. REAL만 지원합니다.");
        }

        upsert(APPKEY_SERVICE, request.appKey());
        upsert(SECRET_SERVICE, request.secretKey());
        auditLogService.log("CREDENTIAL", "SAVE", "environment=REAL source=KEYCHAIN");
        return BaseResponse.ok("키체인에 저장했습니다.");
    }

    public BaseResponse delete() {
        deleteEntry(APPKEY_SERVICE);
        deleteEntry(SECRET_SERVICE);
        auditLogService.log("CREDENTIAL", "DELETE", "environment=REAL source=KEYCHAIN");
        return BaseResponse.ok("키체인에서 삭제했습니다.");
    }

    public CredentialPair getRequiredForIssue() {
        String appKey = readRequired(APPKEY_SERVICE);
        String secretKey = readRequired(SECRET_SERVICE);
        return new CredentialPair(appKey, secretKey);
    }

    private void upsert(String serviceName, String value) {
        CommandResult result = commandExecutor.execute(List.of(
            "security",
            "add-generic-password",
            "-a",
            ACCOUNT_NAME,
            "-s",
            serviceName,
            "-w",
            value,
            "-U"
        ));

        if (result.exitCode() != 0) {
            throw new ApiException(8103, "키체인 접근 권한을 확인하세요.");
        }
    }

    private String readRequired(String serviceName) {
        CommandResult result = commandExecutor.execute(List.of(
            "security",
            "find-generic-password",
            "-a",
            ACCOUNT_NAME,
            "-s",
            serviceName,
            "-w"
        ));

        if (result.exitCode() != 0) {
            if (isMissing(result)) {
                throw new ApiException(1511, "키체인에 저장된 키가 없습니다.");
            }
            throw new ApiException(8103, "키체인 접근 권한을 확인하세요.");
        }

        String trimmed = result.stdout() == null ? "" : result.stdout().trim();
        if (trimmed.isBlank()) {
            throw new ApiException(1511, "키체인에 저장된 키가 없습니다.");
        }

        return trimmed;
    }

    private boolean hasEntry(String serviceName) {
        CommandResult result = commandExecutor.execute(List.of(
            "security",
            "find-generic-password",
            "-a",
            ACCOUNT_NAME,
            "-s",
            serviceName,
            "-w"
        ));

        if (result.exitCode() == 0 && result.stdout() != null && !result.stdout().trim().isBlank()) {
            return true;
        }

        if (result.exitCode() != 0 && !isMissing(result)) {
            throw new ApiException(8103, "키체인 접근 권한을 확인하세요.");
        }

        return false;
    }

    private void deleteEntry(String serviceName) {
        CommandResult result = commandExecutor.execute(List.of(
            "security",
            "delete-generic-password",
            "-a",
            ACCOUNT_NAME,
            "-s",
            serviceName
        ));

        if (result.exitCode() != 0 && !isMissing(result)) {
            throw new ApiException(8103, "키체인 접근 권한을 확인하세요.");
        }
    }

    private boolean isMissing(CommandResult result) {
        String combined = result.combinedOutput().toLowerCase();
        return combined.contains("could not be found") || combined.contains("not found");
    }

    public record CredentialPair(String appKey, String secretKey) {
    }
}
