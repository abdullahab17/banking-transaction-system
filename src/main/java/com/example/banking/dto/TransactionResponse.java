package com.example.banking.dto;

import com.example.banking.domain.BankTransaction;
import com.example.banking.domain.TransactionStatus;
import com.example.banking.domain.TransactionType;
import com.example.banking.risk.RiskLevel;

import java.math.BigDecimal;
import java.time.Instant;

public record TransactionResponse(
        String reference,
        TransactionType type,
        TransactionStatus status,
        BigDecimal amount,
        String currency,
        String sourceAccountNumber,
        String targetAccountNumber,
        String description,
        int riskScore,
        RiskLevel riskLevel,
        String riskReasons,
        Instant createdAt) {

    public static TransactionResponse from(BankTransaction t) {
        return new TransactionResponse(
                t.getReference(), t.getType(), t.getStatus(), t.getAmount(), t.getCurrency(),
                t.getSourceAccount() == null ? null : t.getSourceAccount().getAccountNumber(),
                t.getTargetAccount() == null ? null : t.getTargetAccount().getAccountNumber(),
                t.getDescription(), t.getRiskScore(), t.getRiskLevel(), t.getRiskReasons(), t.getCreatedAt());
    }
}
