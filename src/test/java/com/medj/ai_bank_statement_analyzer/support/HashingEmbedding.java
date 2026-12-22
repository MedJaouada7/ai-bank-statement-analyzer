package com.medj.ai_bank_statement_analyzer.support;

import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.EmbeddingPort;
import java.util.Locale;

/**
 * A simple hashing-based embedding implementation for testing purposes. Hashes character trigrams
 * into 768 numbers, so similar strings are close, which makes the tests meaningful without Ollama.
 */
public final class HashingEmbedding implements EmbeddingPort {

    public static final int DIMENSIONS = 768;

    @Override
    public float[] embed(String text) {
        float[] vector = new float[DIMENSIONS];
        String padded = "  " + text.toUpperCase(Locale.ROOT) + "  ";
        for (int i = 0; i + 3 <= padded.length(); i++) {
            vector[Math.floorMod(padded.substring(i, i + 3).hashCode(), DIMENSIONS)] += 1f;
        }
        double norm = 0;
        for (float value : vector) {
            norm += value * value;
        }
        norm = Math.sqrt(norm);
        if (norm > 0) {
            for (int i = 0; i < vector.length; i++) {
                vector[i] /= (float) norm;
            }
        }
        return vector;
    }

    @Override
    public String modelName() {
        return "test-hash-v1";
    }
}
