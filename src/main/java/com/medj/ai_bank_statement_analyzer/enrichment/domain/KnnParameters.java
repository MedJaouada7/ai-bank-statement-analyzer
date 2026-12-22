package com.medj.ai_bank_statement_analyzer.enrichment.domain;

/**
 * Configures the similarity-based voting process.
 *
 * @param k maximum number of nearest neighbors considered
 * @param minSimilarity minimum similarity required for a neighbor to participate
 * @param minAgreement minimum winning vote proportion required to accept a decision
 */
public record KnnParameters(int k, double minSimilarity, double minAgreement) {}
