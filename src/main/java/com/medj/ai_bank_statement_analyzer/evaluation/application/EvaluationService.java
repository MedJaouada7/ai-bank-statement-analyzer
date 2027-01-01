package com.medj.ai_bank_statement_analyzer.evaluation.application;

import com.medj.ai_bank_statement_analyzer.enrichment.PipelineProbe;
import com.medj.ai_bank_statement_analyzer.evaluation.EvaluationApi;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.DatasetValidator;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.EvalItem;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.ItemResult;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.Metrics;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.MetricsCalculator;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.Split;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
class EvaluationService implements EvaluationApi {

    /** A user without history: only the global rules and the shared seed examples apply to it. */
    static final UserId EVAL_USER = new UserId(-1);

    private final PipelineProbe probe;
    private final ReportWriter writer = new ReportWriter();

    EvaluationService(PipelineProbe probe) {
        this.probe = probe;
    }

    @Override
    public RunSummary run(RunRequest request) {
        Split split = Split.parse(request.split());
        if (split == Split.SEED) {
            throw new IllegalArgumentException(
                    "The seed set holds the examples of the kNN stage and cannot be evaluated");
        }
        List<EvalConfiguration> configurations = EvalConfiguration.parse(request.configurations());

        Map<Split, List<EvalItem>> dataset = DatasetLoader.load(request.datasetDir());
        List<String> errors =
                DatasetValidator.validate(dataset.values().stream().flatMap(List::stream).toList());
        if (!errors.isEmpty()) {
            throw new IllegalStateException(
                    "The dataset is invalid:\n - " + String.join("\n - ", errors));
        }
        probe.checkSharedExamples()
                .ifPresent(
                        problem -> {
                            throw new IllegalStateException(problem);
                        });

        String datasetName = request.datasetDir().getFileName().toString();
        Path directory = request.runsDir().resolve(datasetName).resolve(split.directoryName());
        if (split == Split.TEST && !request.allowTestRerun() && Files.exists(directory)) {
            throw new IllegalStateException(
                    ("Test results already exist in %s. The test set is run once per "
                                    + "configuration. Pass --eval.allow-test-rerun=true to overwrite them, and then treat the "
                                    + "test set as used.")
                            .formatted(directory));
        }

        Set<String> seedGroups =
                dataset.get(Split.SEED).stream().map(EvalItem::group).collect(Collectors.toSet());
        List<ConfigRun> runs = new ArrayList<>();
        for (EvalConfiguration configuration : configurations) {
            runs.add(evaluate(configuration, dataset.get(split), seedGroups));
        }
        // Everything is written at the end, so a failed run does not use up the test set.
        writer.write(directory, datasetName, split, probe.settings(), runs);

        return new RunSummary(
                directory,
                runs.stream()
                        .map(
                                run ->
                                        new ConfigSummary(
                                                run.configuration().directoryName(),
                                                run.metrics().accuracy().total(),
                                                run.metrics().accuracy().successes(),
                                                run.metrics().autoAcceptCoverage().successes(),
                                                run.metrics().autoAcceptPrecision().successes(),
                                                run.metrics().llmReach().successes()))
                        .toList());
    }

    private ConfigRun evaluate(
            EvalConfiguration configuration, List<EvalItem> items, Set<String> seedGroups) {
        System.out.printf("%s (%s)%n", configuration.directoryName(), configuration.stagesText());
        List<ItemResult> results = new ArrayList<>();
        for (EvalItem item : items) {
            PipelineProbe.Outcome outcome =
                    probe.probe(
                            EVAL_USER,
                            configuration.stages(),
                            new PipelineProbe.Input(item.rawDescription(), item.amount()));
            if (outcome.degraded()) {
                throw new IllegalStateException(
                        ("A stage was unavailable while evaluating '%s' (item %s). Check that Ollama is running with "
                                        + "the chat and embedding models. The results would be misleading, so nothing "
                                        + "was written.")
                                .formatted(configuration.directoryName(), item.id()));
            }
            results.add(
                    new ItemResult(
                            item,
                            outcome.category(),
                            outcome.stage(),
                            outcome.needsReview(),
                            outcome.reachedLlm(),
                            outcome.latencyMillis(),
                            seedGroups.contains(item.group())));
            if (results.size() % 10 == 0) {
                System.out.printf("  %d / %d%n", results.size(), items.size());
            }
        }
        Metrics metrics = MetricsCalculator.compute(results);
        System.out.printf(
                "  accuracy %d / %d%n", metrics.accuracy().successes(), metrics.accuracy().total());
        return new ConfigRun(configuration, List.copyOf(results), metrics);
    }
}
