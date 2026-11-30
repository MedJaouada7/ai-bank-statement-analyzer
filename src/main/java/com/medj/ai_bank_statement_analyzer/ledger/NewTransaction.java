package com.medj.ai_bank_statement_analyzer.ledger;

import java.math.BigDecimal;
import java.time.LocalDate;

public record NewTransaction(LocalDate date, BigDecimal amount, String description) {}
