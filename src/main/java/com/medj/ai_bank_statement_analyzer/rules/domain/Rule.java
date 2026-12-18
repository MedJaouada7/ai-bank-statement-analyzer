package com.medj.ai_bank_statement_analyzer.rules.domain;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;

/**
 * userId is null for a global rule. channel is null when the rule applies to any payment channel.
 */
public record Rule(
        long id,
        Long userId,
        RuleType type,
        String matchValue,
        String channel,
        Category category,
        String merchantName,
        int priority) {}
