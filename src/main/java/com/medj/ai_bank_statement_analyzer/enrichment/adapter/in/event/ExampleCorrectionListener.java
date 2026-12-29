package com.medj.ai_bank_statement_analyzer.enrichment.adapter.in.event;

import com.medj.ai_bank_statement_analyzer.enrichment.application.CorrectionLearner;
import com.medj.ai_bank_statement_analyzer.shared.events.CategoryCorrected;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Learns from a user's decision once it has been saved. */
@Component
class ExampleCorrectionListener {

    private final CorrectionLearner learner;

    ExampleCorrectionListener(CorrectionLearner learner) {
        this.learner = learner;
    }

    /**
     * Stores the user's decision as a labeled example. If the embedding model is down, the listener
     * fails and Modulith keeps the event as unprocessed. The decision itself is not affected.
     *
     * @param event the decision
     */
    @ApplicationModuleListener
    void on(CategoryCorrected event) {
        learner.learn(
                event.owner(),
                event.normalizedDescription(),
                event.category(),
                event.merchantName());
    }
}
