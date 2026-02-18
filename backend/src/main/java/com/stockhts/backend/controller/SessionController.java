package com.stockhts.backend.controller;

import com.stockhts.backend.dto.BaseResponse;
import com.stockhts.backend.dto.session.TokenIssueRequest;
import com.stockhts.backend.dto.session.TokenIssueResponse;
import com.stockhts.backend.dto.session.TokenRevokeRequest;
import com.stockhts.backend.service.SessionService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/session/token")
public class SessionController {

    private final SessionService sessionService;

    public SessionController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @PostMapping("/issue")
    public TokenIssueResponse issue(@Valid @RequestBody TokenIssueRequest request) {
        return sessionService.issue(request);
    }

    @PostMapping("/revoke")
    public BaseResponse revoke(@Valid @RequestBody TokenRevokeRequest request) {
        return sessionService.revoke(request.token());
    }
}
