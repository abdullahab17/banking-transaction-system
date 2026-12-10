package com.example.banking.risk;

import com.example.banking.domain.TransactionType;

import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.List;

/**
 * Everything the scoring engine needs, gathered by the service layer.
 * Keeping it a plain value object makes the engine easy to unit test.
 */
public record RiskContext(
        TransactionType type,
        BigDecimal amount,
        BigDecimal balance,
        List<BigDecimal> recentOutgoingAmounts,
        long transactionsLast10Minutes,
        ZonedDateTime time) {
}
