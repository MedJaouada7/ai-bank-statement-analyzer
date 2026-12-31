package com.medj.ai_bank_statement_analyzer.enrichment.application;

import com.medj.ai_bank_statement_analyzer.enrichment.EnrichmentApi;
import com.medj.ai_bank_statement_analyzer.enrichment.PipelineProbe;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationUpdate;
import com.medj.ai_bank_statement_analyzer.ledger.LedgerApi;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionForCategorization;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/** Categorizes imported transactions with the stages that are enabled in the configuration. */
@Service
class EnrichmentService implements EnrichmentApi {

    private final LedgerApi ledger;
    private final CategorizationPipeline pipeline;
    private final KnnProperties knnProperties;
    private final LlmProperties llmProperties;

    EnrichmentService(
            LedgerApi ledger,
            CategorizationPipeline pipeline,
            KnnProperties knnProperties,
            LlmProperties llmProperties) {
        this.ledger = ledger;
        this.pipeline = pipeline;
        this.knnProperties = knnProperties;
        this.llmProperties = llmProperties;
    }

    @Override
    public CategorizationSummary categorize(UserId owner, List<Long> transactionIds) {
        List<TransactionForCategorization> transactions =
                ledger.findForCategorization(owner, transactionIds);
        CategorizationPipeline.Run run =
                pipeline.open(
                        owner,
                        new PipelineProbe.Stages(
                                true, knnProperties.enabled(), llmProperties.enabled()));
        List<CategorizationUpdate> updates = new ArrayList<>();
        for (TransactionForCategorization transaction : transactions) {
            run.classify(transaction).update().ifPresent(updates::add);
        }
        ledger.saveCategorizations(owner, updates);
        return new CategorizationSummary(
                transactions.size(), updates.size(), transactions.size() - updates.size());
    }
}
