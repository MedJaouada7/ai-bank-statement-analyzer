package com.medj.ai_bank_statement_analyzer.rules.adapter.in;

import com.medj.ai_bank_statement_analyzer.rules.RulesApi;
import com.medj.ai_bank_statement_analyzer.shared.events.CategoryCorrected;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Turns a user's decision into an exact rule once the decision has been saved. */
@Component
class RuleCorrectionListener {

    private final RulesApi rules;

    RuleCorrectionListener(RulesApi rules) {
        this.rules = rules;
    }

    /**
     * Stores the decision as the user's exact rule.
     *
     * @param event the decision
     */
    @ApplicationModuleListener
    void on(CategoryCorrected event) {
        rules.rememberCorrection(
                event.owner(),
                event.normalizedDescription(),
                event.category(),
                event.merchantName());
    }
}
