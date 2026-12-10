package com.example.banking.dto;

import com.example.banking.domain.Account;

import java.math.BigDecimal;
import java.time.Instant;

public record AccountResponse(Long id, String accountNumber, String currency, BigDecimal balance, Instant createdAt) {

    public static AccountResponse from(Account a) {
        return new AccountResponse(a.getId(), a.getAccountNumber(), a.getCurrency(), a.getBalance(), a.getCreatedAt());
    }
}
