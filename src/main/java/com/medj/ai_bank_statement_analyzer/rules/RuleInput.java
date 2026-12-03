package com.medj.ai_bank_statement_analyzer.rules;

import java.math.BigDecimal;

public record RuleInput(
        String normalizedDescription, String channel, String mccCode, BigDecimal amount) {}
