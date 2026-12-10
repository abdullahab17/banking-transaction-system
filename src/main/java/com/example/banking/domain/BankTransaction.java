package com.example.banking.domain;

import com.example.banking.risk.RiskAssessment;
import com.example.banking.risk.RiskLevel;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "transactions")
public class BankTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 36, updatable = false)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionStatus status;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_account_id")
    private Account sourceAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_account_id")
    private Account targetAccount;

    @Column(length = 255)
    private String description;

    @Column(name = "risk_score", nullable = false)
    private int riskScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", nullable = false, length = 10)
    private RiskLevel riskLevel;

    @Column(name = "risk_reasons", length = 500)
    private String riskReasons;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected BankTransaction() {
    }

    public BankTransaction(TransactionType type, BigDecimal amount, String currency,
                           Account source, Account target, String description, RiskAssessment risk) {
        this.reference = UUID.randomUUID().toString();
        this.type = type;
        this.status = TransactionStatus.COMPLETED;
        this.amount = amount;
        this.currency = currency;
        this.sourceAccount = source;
        this.targetAccount = target;
        this.description = description;
        this.riskScore = risk.score();
        this.riskLevel = risk.level();
        String joined = String.join("; ", risk.reasons());
        this.riskReasons = joined.isEmpty() ? null : (joined.length() > 500 ? joined.substring(0, 500) : joined);
    }

    public void block() {
        this.status = TransactionStatus.BLOCKED;
    }

    public Long getId() { return id; }
    public String getReference() { return reference; }
    public TransactionType getType() { return type; }
    public TransactionStatus getStatus() { return status; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public Account getSourceAccount() { return sourceAccount; }
    public Account getTargetAccount() { return targetAccount; }
    public String getDescription() { return description; }
    public int getRiskScore() { return riskScore; }
    public RiskLevel getRiskLevel() { return riskLevel; }
    public String getRiskReasons() { return riskReasons; }
    public Instant getCreatedAt() { return createdAt; }
}
