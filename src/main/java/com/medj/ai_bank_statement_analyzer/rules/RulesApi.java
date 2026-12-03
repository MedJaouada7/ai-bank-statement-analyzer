package com.medj.ai_bank_statement_analyzer.rules;

import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;

/** Published API of the rules module. */
public interface RulesApi {

    /**
     * A matcher holding the global rules and this user's rules. Build one per batch, not per
     * transaction.
     */
    RuleMatcher matcherFor(UserId user);
}
