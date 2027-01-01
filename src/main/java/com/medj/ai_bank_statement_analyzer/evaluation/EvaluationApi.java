package com.medj.ai_bank_statement_analyzer.evaluation;

import java.nio.file.Path;
import java.util.List;

/** Published API of the evaluation module. */
public interface EvaluationApi {

    /**
     * What to evaluate.
     *
     * @param datasetDir the dataset directory, for example {@code eval/datasets/v1}
     * @param runsDir where the results are written
     * @param split {@code validation} or {@code test}
     * @param configurations configuration names such as {@code hybrid}, or {@code all}
     * @param allowTestRerun true to overwrite existing test results. The test set must then be
     *     treated as used.
     */
    record RunRequest(
            Path datasetDir,
            Path runsDir,
            String split,
            List<String> configurations,
            boolean allowTestRerun) {}

    /**
     * The headline numbers of one configuration.
     *
     * @param configuration the configuration name
     * @param total number of items
     * @param correct number of correct items
     * @param autoAccepted number of items that need no review
     * @param autoAcceptedCorrect number of correct items among the auto-accepted ones
     * @param reachedLlm number of items that reached the language model stage
     */
    record ConfigSummary(
            String configuration,
            int total,
            int correct,
            int autoAccepted,
            int autoAcceptedCorrect,
            int reachedLlm) {}

    /**
     * What a run produced.
     *
     * @param directory the directory holding the reports
     * @param configurations the headline numbers per configuration
     */
    record RunSummary(Path directory, List<ConfigSummary> configurations) {}

    /**
     * Runs the configurations on a split and writes the reports. Nothing is written if the run
     * fails.
     *
     * @param request what to evaluate
     * @return a summary
     * @throws IllegalArgumentException for an unknown split or configuration, or a missing dataset
     *     file
     * @throws IllegalStateException if the dataset is invalid, the shared examples are stale, a
     *     stage was unavailable, or the test results already exist
     */
    RunSummary run(RunRequest request);
}
