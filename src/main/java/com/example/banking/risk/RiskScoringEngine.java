package com.example.banking.risk;

import com.example.banking.domain.TransactionType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * AI-assisted fraud / anomaly scoring.
 *
 * Combines a statistical anomaly detector (z-score of the amount against the
 * account's own history) with explainable behavioural rules (amount size,
 * velocity, balance draining, unusual hour). Every point of the score is
 * backed by a human-readable reason, which matters in regulated banking:
 * decisions must be explainable and auditable.
 *
 * The engine is intentionally isolated behind {@link #assess(RiskContext)} so a
 * trained model (for example a gradient-boosted classifier or an external ML
 * service) can replace it without touching the rest of the system.
 */
@Component
public class RiskScoringEngine {

    static final int BLOCK_THRESHOLD = 70;
    static final int REVIEW_THRESHOLD = 40;
    private static final int MIN_HISTORY = 5;

    private static final BigDecimal LARGE = new BigDecimal("5000");
    private static final BigDecimal VERY_LARGE = new BigDecimal("10000");
    private static final BigDecimal DRAIN_MIN_AMOUNT = new BigDecimal("500");
    private static final BigDecimal DRAIN_RATIO = new BigDecimal("0.90");

    public RiskAssessment assess(RiskContext ctx) {
        int score = 0;
        List<String> reasons = new ArrayList<>();
        boolean outgoing = ctx.type() != TransactionType.DEPOSIT;

        // 1) Amount size (money-laundering style thresholds)
        if (ctx.amount().compareTo(VERY_LARGE) >= 0) {
            score += 35;
            reasons.add("Very large amount (>= 10,000)");
        } else if (ctx.amount().compareTo(LARGE) >= 0) {
            score += 20;
            reasons.add("Large amount (>= 5,000)");
        }

        if (outgoing) {
            // 2) Statistical anomaly versus the account's own spending history
            score += anomalyScore(ctx, reasons);

            // 3) Balance draining
            if (ctx.amount().compareTo(DRAIN_MIN_AMOUNT) >= 0
                    && ctx.balance().signum() > 0
                    && ctx.amount().compareTo(ctx.balance().multiply(DRAIN_RATIO)) >= 0) {
                score += 20;
                reasons.add("Transaction drains at least 90% of the account balance");
            }
        }

        // 4) Velocity
        if (ctx.transactionsLast10Minutes() >= 5) {
            score += 30;
            reasons.add("High transaction velocity (" + ctx.transactionsLast10Minutes() + " in 10 minutes)");
        }

        // 5) Unusual hour
        if (ctx.time().getHour() < 5) {
            score += 10;
            reasons.add("Unusual hour (00:00-05:00)");
        }

        score = Math.min(score, 100);
        RiskLevel level = score >= BLOCK_THRESHOLD ? RiskLevel.HIGH
                : score >= REVIEW_THRESHOLD ? RiskLevel.MEDIUM
                : RiskLevel.LOW;
        return new RiskAssessment(score, level, List.copyOf(reasons));
    }

    private int anomalyScore(RiskContext ctx, List<String> reasons) {
        List<BigDecimal> history = ctx.recentOutgoingAmounts();
        if (history == null || history.size() < MIN_HISTORY) {
            return 0; // not enough data to call anything an anomaly
        }
        double[] values = history.stream().mapToDouble(BigDecimal::doubleValue).toArray();
        double mean = Arrays.stream(values).average().orElse(0);
        double variance = Arrays.stream(values).map(v -> (v - mean) * (v - mean)).sum() / values.length;
        double std = Math.sqrt(variance);
        if (std < 0.01) {
            std = Math.max(mean * 0.1, 1.0); // floor so identical past amounts do not divide by ~0
        }
        double z = (ctx.amount().doubleValue() - mean) / std;
        if (z >= 3.0) {
            reasons.add(String.format(Locale.ROOT,
                    "Amount deviates strongly from account history (z-score %.1f)", z));
            return 40;
        }
        if (z >= 2.0) {
            reasons.add(String.format(Locale.ROOT,
                    "Amount is unusual compared to account history (z-score %.1f)", z));
            return 25;
        }
        return 0;
    }
}
