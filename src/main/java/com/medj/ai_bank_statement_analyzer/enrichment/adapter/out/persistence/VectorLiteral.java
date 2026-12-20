package com.medj.ai_bank_statement_analyzer.enrichment.adapter.out.persistence;

/**
 * Converts embedding vectors into pgvector-compatible string literals.
 */
final class VectorLiteral {

    private VectorLiteral() {}

    /** The text form pgvector accepts: [0.1,0.2,0.3]. */
    static String of(float[] vector) {
        StringBuilder text = new StringBuilder("[");
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                text.append(',');
            }
            text.append(vector[i]);
        }
        return text.append(']').toString();
    }
}