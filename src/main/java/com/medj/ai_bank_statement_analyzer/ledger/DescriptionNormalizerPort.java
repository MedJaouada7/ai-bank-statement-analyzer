package com.medj.ai_bank_statement_analyzer.ledger;

/** interface that's implemented by the enrichment module and used by the ledger module */
public interface DescriptionNormalizerPort {
    String normalize(String rawDescription);

    int version();
}
