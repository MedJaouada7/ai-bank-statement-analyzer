package com.medj.ai_bank_statement_analyzer.rules;

import java.util.Optional;

public interface RuleMatcher {
    Optional<RuleMatch> match(RuleInput input);
}
