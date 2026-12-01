package com.medj.ai_bank_statement_analyzer.ledger;

public record StatementImportResult(long statementId, int imported, int duplicates) {}
