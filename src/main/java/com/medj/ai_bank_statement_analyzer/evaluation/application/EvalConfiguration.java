package com.medj.ai_bank_statement_analyzer.evaluation.application;

import com.medj.ai_bank_statement_analyzer.enrichment.PipelineProbe;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** The pipeline configurations that are compared. */
enum EvalConfiguration {
    RULES_ONLY("rules-only", new PipelineProbe.Stages(true, false, false)),
    KNN_ONLY("knn-only", new PipelineProbe.Stages(false, true, false)),
    LLM_ONLY("llm-only", new PipelineProbe.Stages(false, false, true)),
    RULES_KNN("rules-knn", new PipelineProbe.Stages(true, true, false)),
    HYBRID("hybrid", new PipelineProbe.Stages(true, true, true));

    private final String directoryName;
    private final PipelineProbe.Stages stages;

    EvalConfiguration(String directoryName, PipelineProbe.Stages stages) {
        this.directoryName = directoryName;
        this.stages = stages;
    }

    /** The name used on the command line and as directory name. */
    String directoryName() {
        return directoryName;
    }

    /** The stages this configuration runs. */
    PipelineProbe.Stages stages() {
        return stages;
    }

    /** The stages as text for reports, for example {@code rules, kNN, LLM}. */
    String stagesText() {
        List<String> names = new ArrayList<>();
        if (stages.rules()) {
            names.add("rules");
        }
        if (stages.knn()) {
            names.add("kNN");
        }
        if (stages.llm()) {
            names.add(stages.knn() ? "LLM with retrieved examples" : "LLM without examples");
        }
        return String.join(", ", names);
    }

    /**
     * Reads configuration names.
     *
     * @param names names such as {@code hybrid}, or {@code all} for every configuration
     * @return the configurations, each once, in declaration order
     * @throws IllegalArgumentException for an unknown name
     */
    static List<EvalConfiguration> parse(List<String> names) {
        if (names.isEmpty() || names.stream().anyMatch(name -> name.equalsIgnoreCase("all"))) {
            return List.of(values());
        }
        List<EvalConfiguration> result = new ArrayList<>();
        for (String name : names) {
            EvalConfiguration found =
                    Arrays.stream(values())
                            .filter(
                                    configuration ->
                                            configuration.directoryName.equals(
                                                    name.strip().toLowerCase(Locale.ROOT)))
                            .findFirst()
                            .orElseThrow(
                                    () ->
                                            new IllegalArgumentException(
                                                    "Unknown configuration '%s'. Use: %s or all"
                                                            .formatted(
                                                                    name,
                                                                    Arrays.stream(values())
                                                                            .map(
                                                                                    EvalConfiguration
                                                                                            ::directoryName)
                                                                            .toList())));
            if (!result.contains(found)) {
                result.add(found);
            }
        }
        return result;
    }
}
