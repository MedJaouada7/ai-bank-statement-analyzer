package com.medj.ai_bank_statement_analyzer.shared.events;

import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import java.util.List;

public record TransactionsImported(UserId owner, long accountId, List<Long> transactionIds) {}
