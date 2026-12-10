package com.example.banking.risk;

import com.example.banking.domain.TransactionType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RiskScoringEngineTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final ZonedDateTime NOON = ZonedDateTime.of(2026, 1, 15, 12, 0, 0, 0, ZONE);
    private static final ZonedDateTime NIGHT = ZonedDateTime.of(2026, 1, 15, 3, 0, 0, 0, ZONE);
    private static final List<BigDecimal> TYPICAL_HISTORY = List.of(
            bd("50"), bd("55"), bd("60"), bd("45"), bd("52"), bd("58"), bd("49"));

    private RiskScoringEngine engine;

    @BeforeEach
    void setUp() {
        engine = new RiskScoringEngine();
    }

    @Test
    @DisplayName("Normal small withdrawal is LOW risk")
    void normalWithdrawalIsLow() {
        RiskAssessment r = engine.assess(new RiskContext(
                TransactionType.WITHDRAWAL, bd("40"), bd("1000"), TYPICAL_HISTORY, 0, NOON));
        assertThat(r.level()).isEqualTo(RiskLevel.LOW);
        assertThat(r.score()).isZero();
        assertThat(r.reasons()).isEmpty();
    }

    @Test
    @DisplayName("Statistical outlier plus large amount is MEDIUM risk")
    void outlierIsMedium() {
        RiskAssessment r = engine.assess(new RiskContext(
                TransactionType.WITHDRAWAL, bd("5000"), bd("100000"), TYPICAL_HISTORY, 0, NOON));
        assertThat(r.level()).isEqualTo(RiskLevel.MEDIUM);
        assertThat(r.reasons()).anyMatch(s -> s.contains("deviates strongly"));
    }

    @Test
    @DisplayName("Several strong signals together are HIGH risk and capped at 100")
    void combinedSignalsAreHigh() {
        RiskAssessment r = engine.assess(new RiskContext(
                TransactionType.TRANSFER, bd("20000"), bd("21000"), TYPICAL_HISTORY, 6, NIGHT));
        assertThat(r.level()).isEqualTo(RiskLevel.HIGH);
        assertThat(r.score()).isEqualTo(100);
        assertThat(r.reasons()).hasSizeGreaterThanOrEqualTo(4);
    }

    @Test
    @DisplayName("Deposits are not checked against outgoing spending history")
    void depositIgnoresOutlierRule() {
        RiskAssessment r = engine.assess(new RiskContext(
                TransactionType.DEPOSIT, bd("5000"), bd("100"), TYPICAL_HISTORY, 0, NOON));
        assertThat(r.level()).isEqualTo(RiskLevel.LOW);
        assertThat(r.reasons()).noneMatch(s -> s.contains("z-score"));
    }

    @Test
    @DisplayName("Too little history means no anomaly is reported")
    void tooLittleHistory() {
        RiskAssessment r = engine.assess(new RiskContext(
                TransactionType.WITHDRAWAL, bd("300"), bd("10000"),
                List.of(bd("10"), bd("12"), bd("11")), 0, NOON));
        assertThat(r.score()).isZero();
    }

    @Test
    @DisplayName("High velocity alone raises the score")
    void velocityRaisesScore() {
        RiskAssessment r = engine.assess(new RiskContext(
                TransactionType.WITHDRAWAL, bd("20"), bd("1000"), TYPICAL_HISTORY, 7, NOON));
        assertThat(r.score()).isEqualTo(30);
        assertThat(r.reasons()).anyMatch(s -> s.contains("velocity"));
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }
}
