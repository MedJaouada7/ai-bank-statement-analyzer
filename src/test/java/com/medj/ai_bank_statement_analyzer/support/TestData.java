package com.medj.ai_bank_statement_analyzer.support;

import com.medj.ai_bank_statement_analyzer.ledger.NewTransaction;
import com.medj.ai_bank_statement_analyzer.ledger.StatementImport;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Helper methods for creating test transactions and statements. */
public final class TestData {

    private TestData() {}

    public static NewTransaction tx(String date, String amount, String description) {
        return new NewTransaction(LocalDate.parse(date), new BigDecimal(amount), description);
    }

    /** A statement with a unique file hash, so it can be imported repeatedly. */
    public static StatementImport statement(NewTransaction... transactions) {
        return new StatementImport(
                "test.pdf",
                UUID.randomUUID().toString(),
                LocalDate.of(2025, 10, 1),
                LocalDate.of(2025, 10, 31),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                "VERIFIED",
                List.of(transactions));
    }
}
