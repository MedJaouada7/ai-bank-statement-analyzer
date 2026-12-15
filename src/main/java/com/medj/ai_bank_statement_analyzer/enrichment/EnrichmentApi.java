package com.medj.ai_bank_statement_analyzer.enrichment;

import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import java.util.List;

/** Published API of the enrichment module. */
public interface EnrichmentApi {

    /**
     * Categorizes the given transactions of this user with every stage available.
     *
     * @return a summary of the categorization results, including how many transactions were
     *     processed, categorized, and unresolved.
     */
    CategorizationSummary categorize(UserId owner, List<Long> transactionIds);

    record CategorizationSummary(int processed, int categorized, int unresolved) {}
}
