package com.medj.ai_bank_statement_analyzer.shared.events;

import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import java.util.List;

/** Notifies other modules that new transactions have been imported. */
public record TransactionsImported(
        UserId owner, long accountId, long statementId, List<Long> transactionIds) {}
