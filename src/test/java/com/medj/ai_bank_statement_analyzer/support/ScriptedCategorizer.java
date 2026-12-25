package com.medj.ai_bank_statement_analyzer.support;

import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizationPrompt;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizerPort;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.HashMap;
import java.util.Map;

/**
 * A fake language model for tests: answers by keyword, counts its calls, and can be told to fail.
 */
public final class ScriptedCategorizer implements CategorizerPort {

    private final Map<String, Category> answers = new HashMap<>();
    private int calls = 0;
    private boolean failing;

    /**
     * Answers {@code category} whenever the question contains {@code fragment}. Unknown questions
     * get OTHER.
     */
    public void answer(String fragment, Category category) {
        answers.put(fragment, category);
    }

    /** Makes every call fail (or work again). */
    public void fail(boolean failing) {
        this.failing = failing;
    }

    /** Number of calls since the last reset. */
    public int calls() {
        return calls;
    }

    /** Forgets all answers, the call count and the failure mode. */
    public void reset() {
        answers.clear();
        calls = 0;
        failing = false;
    }

    @Override
    public Category classify(CategorizationPrompt prompt) {
        calls++;

        if (failing) {
            throw new IllegalStateException("scripted failure");
        }

        return answers.entrySet().stream()
                .filter(entry -> prompt.question().contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(Category.OTHER);
    }
}
