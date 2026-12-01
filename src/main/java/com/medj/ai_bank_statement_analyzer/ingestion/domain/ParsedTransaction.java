package com.medj.ai_bank_statement_analyzer.ingestion.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Represents a parsed bank transaction with its details. */
public record ParsedTransaction(LocalDate date, BigDecimal amount, String description) {}
