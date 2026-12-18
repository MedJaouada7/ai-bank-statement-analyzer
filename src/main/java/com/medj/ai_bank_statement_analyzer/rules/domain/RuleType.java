package com.medj.ai_bank_statement_analyzer.rules.domain;

/**
 * Rule types are ordered from most specific to least specific. Declaration order is used to break
 * ties.
 */
public enum RuleType {
    EXACT,
    MCC,
    KEYWORD,
    REGEX
}
