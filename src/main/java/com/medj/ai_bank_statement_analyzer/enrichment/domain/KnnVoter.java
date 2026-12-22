package com.medj.ai_bank_statement_analyzer.enrichment.domain;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Determines a transaction category through similarity-weighted voting among its nearest labeled
 * neighbors.
 */
public final class KnnVoter {

    private KnnVoter() {}

    /**
     * Selects a category based on the similarity-weighted votes of the nearest neighbors.
     *
     * <p>Returns an empty result when no neighbor meets the similarity threshold or the winning
     * category does not meet the minimum agreement threshold.
     *
     * @param neighbors the labeled neighbors retrieved by similarity search
     * @param parameters the voting configuration
     * @return the resulting decision, or empty if the voting criteria are not met
     */
    public static Optional<KnnDecision> decide(
            List<KnnNeighbor> neighbors, KnnParameters parameters) {
        List<KnnNeighbor> close =
                neighbors.stream()
                        .sorted(Comparator.comparingDouble(KnnNeighbor::similarity).reversed())
                        .limit(parameters.k())
                        .filter(neighbor -> neighbor.similarity() >= parameters.minSimilarity())
                        .toList();
        if (close.isEmpty()) {
            return Optional.empty();
        }

        Map<Category, Double> votes = new EnumMap<>(Category.class);
        double total = 0;
        for (KnnNeighbor neighbor : close) {
            votes.merge(neighbor.category(), neighbor.similarity(), Double::sum);
            total += neighbor.similarity();
        }

        Category winner = null;
        double winnerVotes = -1;
        for (Map.Entry<Category, Double> vote : votes.entrySet()) {
            if (vote.getValue() > winnerVotes) {
                winner = vote.getKey();
                winnerVotes = vote.getValue();
            }
        }

        double agreement = winnerVotes / total;
        if (agreement < parameters.minAgreement()) {
            return Optional.empty();
        }

        Category winningCategory = winner;
        KnnNeighbor best =
                close.stream()
                        .filter(neighbor -> neighbor.category() == winningCategory)
                        .max(Comparator.comparingDouble(KnnNeighbor::similarity))
                        .orElseThrow();
        double similarity = Math.min(1.0, best.similarity());
        return Optional.of(
                new KnnDecision(
                        winningCategory,
                        best.merchantName(),
                        similarity,
                        agreement,
                        Math.min(1.0, similarity * agreement)));
    }
}
