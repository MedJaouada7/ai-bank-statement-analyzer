package com.medj.ai_bank_statement_analyzer.rules.application.port.out;

import com.medj.ai_bank_statement_analyzer.rules.domain.Rule;
import com.medj.ai_bank_statement_analyzer.rules.domain.SeedRule;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import java.util.List;

public interface RuleStorePort {

    /** Active global rules plus this user's active rules. */
    List<Rule> findActive(UserId user);

    /** Inserts or updates a global rule, identified by (type, value, channel). */
    void upsertGlobal(SeedRule rule);
}
