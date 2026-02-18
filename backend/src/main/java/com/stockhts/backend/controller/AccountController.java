package com.stockhts.backend.controller;

import com.stockhts.backend.dto.account.AccountSummaryResponse;
import com.stockhts.backend.dto.account.PositionSnapshotResponse;
import com.stockhts.backend.service.AccountService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/account")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/summary")
    public AccountSummaryResponse summary() {
        return accountService.summary();
    }

    @GetMapping("/positions")
    public List<PositionSnapshotResponse> positions() {
        return accountService.positions();
    }
}
