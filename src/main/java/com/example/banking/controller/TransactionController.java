package com.example.banking.controller;

import com.example.banking.dto.AmountRequest;
import com.example.banking.dto.PageResponse;
import com.example.banking.dto.TransactionResponse;
import com.example.banking.dto.TransferRequest;
import com.example.banking.service.TransactionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@Validated
public class TransactionController {

    private final TransactionService transactionService;

    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    @PostMapping("/accounts/{accountId}/deposits")
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionResponse deposit(@AuthenticationPrincipal UserDetails principal,
                                       @PathVariable Long accountId,
                                       @Valid @RequestBody AmountRequest request) {
        return transactionService.deposit(principal.getUsername(), accountId, request);
    }

    @PostMapping("/accounts/{accountId}/withdrawals")
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionResponse withdraw(@AuthenticationPrincipal UserDetails principal,
                                        @PathVariable Long accountId,
                                        @Valid @RequestBody AmountRequest request) {
        return transactionService.withdraw(principal.getUsername(), accountId, request);
    }

    @PostMapping("/transfers")
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionResponse transfer(@AuthenticationPrincipal UserDetails principal,
                                        @Valid @RequestBody TransferRequest request) {
        return transactionService.transfer(principal.getUsername(), request);
    }

    @GetMapping("/accounts/{accountId}/transactions")
    public PageResponse<TransactionResponse> history(@AuthenticationPrincipal UserDetails principal,
                                                     @PathVariable Long accountId,
                                                     @RequestParam(defaultValue = "0") @Min(0) int page,
                                                     @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return transactionService.history(principal.getUsername(), accountId, page, size);
    }
}
