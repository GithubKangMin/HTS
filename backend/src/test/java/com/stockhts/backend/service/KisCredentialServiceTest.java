package com.stockhts.backend.service;

import com.stockhts.backend.dto.credential.CredentialSaveRequest;
import com.stockhts.backend.dto.credential.CredentialStatusResponse;
import com.stockhts.backend.exception.ApiException;
import com.stockhts.backend.service.command.CommandExecutor;
import com.stockhts.backend.service.command.CommandResult;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class KisCredentialServiceTest {

    @Test
    void status_returns_none_when_keychain_entries_missing() {
        QueueExecutor executor = new QueueExecutor(
            new CommandResult(44, "", "The specified item could not be found in the keychain."),
            new CommandResult(44, "", "The specified item could not be found in the keychain.")
        );
        KisCredentialService service = new KisCredentialService(executor, mock(AuditLogService.class));

        CredentialStatusResponse response = service.status();

        assertFalse(response.configured());
        assertEquals("NONE", response.source());
    }

    @Test
    void save_succeeds_and_audit_log_has_no_sensitive_values() {
        QueueExecutor executor = new QueueExecutor(
            new CommandResult(0, "", ""),
            new CommandResult(0, "", "")
        );
        AuditLogService auditLogService = mock(AuditLogService.class);
        KisCredentialService service = new KisCredentialService(executor, auditLogService);

        var response = service.save(new CredentialSaveRequest("app-key", "secret-key", "REAL"));

        assertEquals(0, response.returnCode());
        assertEquals(2, executor.calls().size());
        verify(auditLogService).log(
            eq("CREDENTIAL"),
            eq("SAVE"),
            argThat(detail ->
                !detail.contains("app-key")
                    && !detail.contains("secret-key")
                    && detail.contains("source=KEYCHAIN"))
        );
    }

    @Test
    void get_required_for_issue_throws_1511_when_missing() {
        QueueExecutor executor = new QueueExecutor(
            new CommandResult(44, "", "could not be found")
        );
        KisCredentialService service = new KisCredentialService(executor, mock(AuditLogService.class));

        ApiException ex = assertThrows(ApiException.class, service::getRequiredForIssue);

        assertEquals(1511, ex.getCode());
    }

    @Test
    void save_throws_8103_when_security_command_fails() {
        QueueExecutor executor = new QueueExecutor(new CommandResult(1, "", "permission denied"));
        KisCredentialService service = new KisCredentialService(executor, mock(AuditLogService.class));

        ApiException ex = assertThrows(
            ApiException.class,
            () -> service.save(new CredentialSaveRequest("app-key", "secret-key", "REAL"))
        );

        assertEquals(8103, ex.getCode());
    }

    private static class QueueExecutor implements CommandExecutor {

        private final Queue<CommandResult> queue = new ArrayDeque<>();
        private final Queue<List<String>> calls = new ArrayDeque<>();

        QueueExecutor(CommandResult... results) {
            for (CommandResult result : results) {
                queue.add(result);
            }
        }

        @Override
        public CommandResult execute(List<String> command) {
            calls.add(command);
            CommandResult next = queue.poll();
            if (next == null) {
                return new CommandResult(1, "", "No result queued");
            }
            return next;
        }

        Queue<List<String>> calls() {
            return calls;
        }
    }
}
