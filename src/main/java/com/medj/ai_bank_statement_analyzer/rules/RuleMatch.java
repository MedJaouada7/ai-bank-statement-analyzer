package com.medj.ai_bank_statement_analyzer.rules;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;

public record RuleMatch(long ruleId, Category category, String merchantName, boolean userRule) {}
