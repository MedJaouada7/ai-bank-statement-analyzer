package com.medj.ai_bank_statement_analyzer.enrichment.domain;

/** Provides mathematical operations on vectors used by the enrichment domain. */
public final class VectorMath {

    private VectorMath() {}

    /**
     * Calculates the cosine similarity between two vectors.
     *
     * <p>Returns zero if either vector has a zero magnitude.
     *
     * @param a the first vector
     * @param b the second vector
     * @return the cosine similarity between the vectors
     * @throws IllegalArgumentException if the vectors have different dimensions
     */
    public static double cosine(float[] a, float[] b) {
        if (a.length != b.length) {
            throw new IllegalArgumentException("vectors have different dimensions");
        }
        double dot = 0;
        double normA = 0;
        double normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        if (normA == 0 || normB == 0) {
            return 0;
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }
}
