package com.example.banking.domain;

public enum TransactionStatus {
    /** Money moved. May still carry a MEDIUM risk flag for review. */
    COMPLETED,
    /** Stopped by the fraud risk engine. No money moved; kept for audit. */
    BLOCKED
}
