package com.example.banking.risk;

import java.util.List;

public record RiskAssessment(int score, RiskLevel level, List<String> reasons) {
}
