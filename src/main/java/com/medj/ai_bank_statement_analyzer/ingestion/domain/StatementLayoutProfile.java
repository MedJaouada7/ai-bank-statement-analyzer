package com.medj.ai_bank_statement_analyzer.ingestion.domain;

import java.util.Set;

public record StatementLayoutProfile(
        Set<String> dateHeaders,
        Set<String> valueHeaders,
        Set<String> labelHeaders,
        Set<String> debitHeaders,
        Set<String> creditHeaders,
        String openingPrefix,
        String closingPrefix,
        String totalsPrefix,
        String carryPrefix) {
    public static final StatementLayoutProfile FRENCH_STANDARD =
            new StatementLayoutProfile(
                    Set.of("DATE"),
                    Set.of("VALEUR"),
                    Set.of("LIBELLE"),
                    Set.of("DEBIT"),
                    Set.of("CREDIT"),
                    "SOLDE PRECEDENT",
                    "NOUVEAU SOLDE",
                    "TOTAL DES MOUVEMENTS",
                    "REPORT");
}
