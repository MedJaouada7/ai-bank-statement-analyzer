package com.medj.ai_bank_statement_analyzer.evaluation.domain;

import java.util.Locale;

/** The three parts of the dataset. */
public enum Split {

    /** The labeled examples of the kNN stage. Never evaluated. */
    SEED,

    /** Used to tune thresholds and prompts. */
    VALIDATION,

    /** Frozen. Run once per configuration. */
    TEST;

    /**
     * Reads a split name.
     *
     * @param text the name, in any case
     * @return the split
     * @throws IllegalArgumentException if the name is unknown
     */
    public static Split parse(String text) {
        try {
            return valueOf(text.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IllegalArgumentException(
                    "Unknown split '" + text + "'. Use validation or test.");
        }
    }

    /**
     * The lower-case name, used for file and directory names.
     *
     * @return for example {@code validation}
     */
    public String directoryName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
