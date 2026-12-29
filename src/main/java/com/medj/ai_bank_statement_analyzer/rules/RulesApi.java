package com.medj.ai_bank_statement_analyzer.rules;

import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;

/** Published API of the rules module. */
public interface RulesApi {

    /**
     * Builds a matcher holding the global rules and this user's rules. Build one per batch, not per
     * transaction.
     *
     * @param user the user whose own rules are included
     * @return the matcher
     */
    RuleMatcher matcherFor(UserId user);

    /**
     * Remembers a decision of the user as an exact rule with the highest priority, so the same
     * description is categorized the same way from now on. A rule for the same description is
     * replaced. Blank descriptions are ignored.
     *
     * @param user the user who decided
     * @param normalizedDescription the normalized description the rule matches
     * @param category the chosen category
     * @param merchantName the merchant name, or null
     */
    void rememberCorrection(
            UserId user, String normalizedDescription, Category category, String merchantName);
}
