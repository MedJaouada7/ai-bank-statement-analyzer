package com.medj.ai_bank_statement_analyzer.shared.events;

import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;

/**
 * Published when a user decides the category of a transaction.
 *
 * <p>Other modules learn from it: the rules module remembers the decision as an exact rule, and the
 * enrichment module stores the description as a labeled example.
 *
 * @param owner the user who decided
 * @param normalizedDescription the normalized description of the transaction
 * @param category the category the user chose
 * @param merchantName the merchant name given by the user, or null
 */
public record CategoryCorrected(
        UserId owner, String normalizedDescription, Category category, String merchantName) {}
