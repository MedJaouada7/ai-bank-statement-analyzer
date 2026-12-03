package com.medj.ai_bank_statement_analyzer.rules.application;

import com.medj.ai_bank_statement_analyzer.rules.RuleMatcher;
import com.medj.ai_bank_statement_analyzer.rules.RulesApi;
import com.medj.ai_bank_statement_analyzer.rules.application.port.out.RuleStorePort;
import com.medj.ai_bank_statement_analyzer.rules.domain.RuleEngine;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class RulesService implements RulesApi {

    private final RuleStorePort store;

    RulesService(RuleStorePort store) {
        this.store = store;
    }

    @Override
    @Transactional(readOnly = true)
    public RuleMatcher matcherFor(UserId user) {
        return new RuleEngine(store.findActive(user));
    }
}
