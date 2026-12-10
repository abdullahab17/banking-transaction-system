package com.example.banking.controller;

import com.example.banking.dto.AccountResponse;
import com.example.banking.dto.CreateAccountRequest;
import com.example.banking.service.AccountService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse create(@AuthenticationPrincipal UserDetails principal,
                                  @Valid @RequestBody CreateAccountRequest request) {
        return accountService.create(principal.getUsername(), request);
    }

    @GetMapping
    public List<AccountResponse> list(@AuthenticationPrincipal UserDetails principal) {
        return accountService.list(principal.getUsername());
    }

    @GetMapping("/{accountId}")
    public AccountResponse get(@AuthenticationPrincipal UserDetails principal, @PathVariable Long accountId) {
        return accountService.get(principal.getUsername(), accountId);
    }
}
