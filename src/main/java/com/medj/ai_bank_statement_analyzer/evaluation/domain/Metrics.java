package com.medj.ai_bank_statement_analyzer.evaluation.domain;

import java.util.List;
import java.util.Map;

/**
 * The measurements of one configuration on one split.
 *
 * <p>An unresolved item counts as wrong in {@code accuracy} and as a missed item in the recall of
 * its class.
 *
 * @param accuracy correct items out of all items
 * @param accuracyOnAnswered correct items out of the items that got a category
 * @param coverage items that got a category out of all items
 * @param autoAcceptCoverage items that got a category and need no review, out of all items
 * @param autoAcceptPrecision correct items out of the auto-accepted ones. The wrong ones skip
 *     review.
 * @param llmReach items that reached the language model stage out of all items
 * @param seenAccuracy accuracy on items whose merchant group is in the seed set
 * @param unseenAccuracy accuracy on items whose merchant group is not in the seed set
 * @param macroF1 mean F1 over the categories that occur in the split
 * @param classes metrics per category, for categories that occur or were predicted
 * @param byStage correct out of decided, per deciding stage
 * @param byTag accuracy per tag
 * @param latencyP50 median latency in milliseconds
 * @param latencyP95 95th percentile latency in milliseconds
 */
public record Metrics(
        Rate accuracy,
        Rate accuracyOnAnswered,
        Rate coverage,
        Rate autoAcceptCoverage,
        Rate autoAcceptPrecision,
        Rate llmReach,
        Rate seenAccuracy,
        Rate unseenAccuracy,
        double macroF1,
        List<ClassMetrics> classes,
        Map<String, Rate> byStage,
        Map<String, Rate> byTag,
        long latencyP50,
        long latencyP95) {}
