package com.medj.ai_bank_statement_analyzer.evaluation.application;

import com.medj.ai_bank_statement_analyzer.evaluation.domain.ItemResult;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.Metrics;
import java.util.List;

/**
 * The outcome of one configuration on one split.
 *
 * @param configuration the configuration
 * @param results one result per item, in dataset order
 * @param metrics the measurements
 */
record ConfigRun(EvalConfiguration configuration, List<ItemResult> results, Metrics metrics) {}
