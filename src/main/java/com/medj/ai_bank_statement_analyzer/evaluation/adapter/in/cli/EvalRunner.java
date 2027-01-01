package com.medj.ai_bank_statement_analyzer.evaluation.adapter.in.cli;

import com.medj.ai_bank_statement_analyzer.evaluation.EvaluationApi;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Runs the evaluation from the command line when the {@code eval} profile is active, then exits.
 *
 * <p>Options: {@code --eval.split} (validation or test), {@code --eval.configs} (names or all),
 * {@code --eval.dataset}, {@code --eval.runs} and {@code --eval.allow-test-rerun}.
 */
@Component
@Profile("eval")
@Order(100) // after the seed rules and the seed examples have been loaded
class EvalRunner implements ApplicationRunner {

    private final EvaluationApi evaluation;
    private final ConfigurableApplicationContext context;
    private final String dataset;
    private final String runs;
    private final String split;
    private final String configurations;
    private final boolean allowTestRerun;

    EvalRunner(
            EvaluationApi evaluation,
            ConfigurableApplicationContext context,
            @Value("${eval.dataset:eval/datasets/v1}") String dataset,
            @Value("${eval.runs:eval/runs}") String runs,
            @Value("${eval.split:validation}") String split,
            @Value("${eval.configs:all}") String configurations,
            @Value("${eval.allow-test-rerun:false}") boolean allowTestRerun) {
        this.evaluation = evaluation;
        this.context = context;
        this.dataset = dataset;
        this.runs = runs;
        this.split = split;
        this.configurations = configurations;
        this.allowTestRerun = allowTestRerun;
    }

    @Override
    public void run(ApplicationArguments args) {
        int exitCode = 0;
        try {
            List<String> names =
                    Arrays.stream(configurations.split(","))
                            .map(String::strip)
                            .filter(name -> !name.isEmpty())
                            .toList();
            EvaluationApi.RunSummary summary =
                    evaluation.run(
                            new EvaluationApi.RunRequest(
                                    Path.of(dataset), Path.of(runs), split, names, allowTestRerun));
            System.out.println("\nResults written to " + summary.directory());
            for (EvaluationApi.ConfigSummary c : summary.configurations()) {
                System.out.printf(
                        "  %-10s correct %d/%d, auto-accepted %d (%d correct), reached LLM %d%n",
                        c.configuration(),
                        c.correct(),
                        c.total(),
                        c.autoAccepted(),
                        c.autoAcceptedCorrect(),
                        c.reachedLlm());
            }
        } catch (RuntimeException e) {
            System.err.println("Evaluation failed: " + e.getMessage());
            exitCode = 1;
        }
        int code = exitCode;
        System.exit(SpringApplication.exit(context, () -> code));
    }
}
