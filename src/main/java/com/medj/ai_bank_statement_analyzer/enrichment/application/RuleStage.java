package com.medj.ai_bank_statement_analyzer.enrichment.application;

import com.medj.ai_bank_statement_analyzer.enrichment.domain.NormalizedDescriptor;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationSource;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationUpdate;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionForCategorization;
import com.medj.ai_bank_statement_analyzer.rules.RuleInput;
import com.medj.ai_bank_statement_analyzer.rules.RuleMatcher;
import java.math.BigDecimal;
import java.util.Optional;

/**
 * Stages 3 and 4 of the pipeline: the user's exact rules and the global rules, in one ordered
 * engine.
 */
final class RuleStage {

    private final RuleMatcher matcher;

    RuleStage(RuleMatcher matcher) {
        this.matcher = matcher;
    }

    Optional<CategorizationUpdate> decide(
            TransactionForCategorization transaction, NormalizedDescriptor descriptor) {
        RuleInput input =
                new RuleInput(
                        descriptor.key(),
                        descriptor.channel().name(),
                        transaction.mccCode(),
                        transaction.amount());
        return matcher.match(input)
                .map(
                        match ->
                                new CategorizationUpdate(
                                        transaction.id(),
                                        match.category(),
                                        match.merchantName(),
                                        BigDecimal.ONE,
                                        CategorizationSource.RULE,
                                        false,
                                        null,
                                        null));
    }
}
