package com.medj.ai_bank_statement_analyzer.rules.application.port.out;

import com.medj.ai_bank_statement_analyzer.rules.domain.Rule;
import com.medj.ai_bank_statement_analyzer.rules.domain.SeedRule;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.List;

public interface RuleStorePort {

    /** Active global rules plus this user's active rules. */
    List<Rule> findActive(UserId user);

    /** Inserts or updates a global rule, identified by (type, value, channel). */
    void upsertGlobal(SeedRule rule);

    /** Inserts or updates the user's exact rule for a description, with priority 0. */
    void upsertUserRule(
            UserId user, String normalizedDescription, Category category, String merchantName);
}
