package com.medj.ai_bank_statement_analyzer.rules.domain;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;

/**
 * A global rule shipped with the application. GENERIC rules use banking vocabulary or a payment
 * channel. MERCHANT rules name a brand and may only cover merchants present in the evaluation seed
 * set (see SeedRulesPolicyTests).
 */
public record SeedRule(
        RuleType type,
        String value,
        String channel,
        Category category,
        String merchant,
        int priority,
        Scope scope) {

    public enum Scope {
        GENERIC,
        MERCHANT
    }

    public Rule toRule(long id) {
        return new Rule(id, null, type, value, channel, category, merchant, priority);
    }
}
