package com.medj.ai_bank_statement_analyzer.enrichment.adapter.in.event;

import com.medj.ai_bank_statement_analyzer.enrichment.EnrichmentApi;
import com.medj.ai_bank_statement_analyzer.shared.events.TransactionsImported;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
class TransactionsImportedListener {

    private final EnrichmentApi enrichment;

    TransactionsImportedListener(EnrichmentApi enrichment) {
        this.enrichment = enrichment;
    }

    /**
     * Runs after the import has committed, in its own transaction. Modulith records the event until
     * it succeeds.
     */
    @ApplicationModuleListener
    void on(TransactionsImported event) {
        enrichment.categorize(event.owner(), event.transactionIds());
    }
}
