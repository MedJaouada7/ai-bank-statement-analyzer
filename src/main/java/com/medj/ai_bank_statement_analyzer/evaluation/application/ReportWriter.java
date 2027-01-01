package com.medj.ai_bank_statement_analyzer.evaluation.application;

import com.medj.ai_bank_statement_analyzer.evaluation.domain.ClassMetrics;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.ItemResult;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.Metrics;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.MetricsCalculator;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.Rate;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.Split;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Writes report.md, items.csv and confusion.csv per configuration, and comparison.md for the whole
 * run.
 */
final class ReportWriter {

    private static final int TOP_CONFUSIONS = 10;

    /**
     * Writes all files of a run.
     *
     * @param directory the split directory, for example {@code eval/runs/v1/validation}
     * @param datasetName the dataset name
     * @param split the evaluated split
     * @param settings the settings that influence the results
     * @param runs one run per configuration
     */
    void write(
            Path directory,
            String datasetName,
            Split split,
            Map<String, String> settings,
            List<ConfigRun> runs) {
        try {
            Files.createDirectories(directory);
            for (ConfigRun run : runs) {
                Path configDirectory = directory.resolve(run.configuration().directoryName());
                Files.createDirectories(configDirectory);
                int[][] confusion = MetricsCalculator.confusion(run.results());
                Files.writeString(
                        configDirectory.resolve("report.md"),
                        report(datasetName, split, settings, run, confusion),
                        StandardCharsets.UTF_8);
                Files.writeString(
                        configDirectory.resolve("items.csv"),
                        items(run.results()),
                        StandardCharsets.UTF_8);
                Files.writeString(
                        configDirectory.resolve("confusion.csv"),
                        confusionCsv(confusion),
                        StandardCharsets.UTF_8);
            }
            Files.writeString(
                    directory.resolve("comparison.md"),
                    comparison(datasetName, split, runs),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(
                    "Cannot write the evaluation results to " + directory, e);
        }
    }

    private String report(
            String datasetName,
            Split split,
            Map<String, String> settings,
            ConfigRun run,
            int[][] confusion) {
        Metrics m = run.metrics();
        StringBuilder md = new StringBuilder();
        md.append("# Evaluation: ")
                .append(run.configuration().directoryName())
                .append(" on ")
                .append(split.directoryName())
                .append("\n\n");
        md.append("- Dataset: ")
                .append(datasetName)
                .append(", ")
                .append(m.accuracy().total())
                .append(" items\n");
        md.append("- Date: ").append(LocalDate.now()).append("\n");
        md.append("- Stages: ").append(run.configuration().stagesText()).append("\n\n");

        md.append("## Setup\n\n| Setting | Value |\n|---|---|\n");
        settings.forEach(
                (key, value) ->
                        md.append("| ").append(key).append(" | ").append(value).append(" |\n"));

        md.append("\n## Results\n\n")
                .append(
                        "An unresolved item counts as wrong in accuracy and macro-F1. Intervals are 95% Wilson intervals.\n\n")
                .append("| Metric | Value | 95% interval | Count |\n|---|---|---|---|\n");
        row(md, "Accuracy", m.accuracy());
        row(md, "Accuracy on answered items", m.accuracyOnAnswered());
        row(md, "Answered (got a category)", m.coverage());
        row(md, "Auto-accepted (no review needed)", m.autoAcceptCoverage());
        row(md, "Precision of auto-accepted items", m.autoAcceptPrecision());
        row(md, "Reached the LLM stage", m.llmReach());
        row(md, "Accuracy, merchants in the seed set", m.seenAccuracy());
        row(md, "Accuracy, merchants not in the seed set", m.unseenAccuracy());
        md.append("| Macro-F1 | ").append(percent(m.macroF1())).append(" | | |\n");
        md.append("| Latency p50 / p95 | ")
                .append(m.latencyP50())
                .append(" / ")
                .append(m.latencyP95())
                .append(" ms | | |\n");

        md.append(
                "\n## By deciding stage\n\n| Stage | Accuracy | 95% interval | Count |\n|---|---|---|---|\n");
        m.byStage().forEach((stage, rate) -> row(md, stage, rate));

        if (!m.byTag().isEmpty()) {
            md.append(
                    "\n## By tag\n\n| Tag | Accuracy | 95% interval | Count |\n|---|---|---|---|\n");
            m.byTag().forEach((tag, rate) -> row(md, tag, rate));
        }

        md.append(
                "\n## By category\n\n| Category | Support | Precision | Recall | F1 |\n|---|---|---|---|---|\n");
        for (ClassMetrics c : m.classes()) {
            md.append("| ")
                    .append(c.category())
                    .append(" | ")
                    .append(c.support())
                    .append(" | ")
                    .append(percent(c.precision()))
                    .append(" | ")
                    .append(percent(c.recall()))
                    .append(" | ")
                    .append(percent(c.f1()))
                    .append(" |\n");
        }

        md.append(
                "\n## Most frequent confusions\n\n| Expected | Predicted | Count |\n|---|---|---|\n");
        topConfusions(confusion)
                .forEach(
                        c ->
                                md.append("| ")
                                        .append(c[0])
                                        .append(" | ")
                                        .append(c[1])
                                        .append(" | ")
                                        .append(c[2])
                                        .append(" |\n"));
        md.append("\nPer-item results: `items.csv`. Full confusion matrix: `confusion.csv`.\n");
        return md.toString();
    }

    private String comparison(String datasetName, Split split, List<ConfigRun> runs) {
        StringBuilder md = new StringBuilder();
        md.append("# Comparison on ")
                .append(split.directoryName())
                .append(" (")
                .append(datasetName)
                .append(", ")
                .append(runs.get(0).metrics().accuracy().total())
                .append(" items)\n\n")
                .append(
                        "Accuracy counts unresolved items as wrong. Intervals are 95% Wilson intervals.\n\n")
                .append(
                        "| Configuration | Accuracy | Macro-F1 | Auto-accepted | Precision of auto-accepted | ")
                .append("Seen merchants | Unseen merchants | Reached LLM | p50 latency |\n")
                .append("|---|---|---|---|---|---|---|---|---|\n");
        for (ConfigRun run : runs) {
            Metrics m = run.metrics();
            md.append("| ")
                    .append(run.configuration().directoryName())
                    .append(" | ")
                    .append(cell(m.accuracy()))
                    .append(" | ")
                    .append(percent(m.macroF1()))
                    .append(" | ")
                    .append(count(m.autoAcceptCoverage()))
                    .append(" | ")
                    .append(cell(m.autoAcceptPrecision()))
                    .append(" | ")
                    .append(cell(m.seenAccuracy()))
                    .append(" | ")
                    .append(cell(m.unseenAccuracy()))
                    .append(" | ")
                    .append(count(m.llmReach()))
                    .append(" | ")
                    .append(m.latencyP50())
                    .append(" ms |\n");
        }
        return md.toString();
    }

    private String items(List<ItemResult> results) {
        StringBuilder csv =
                new StringBuilder(
                        "id,merchant_group,seen_merchant,expected,predicted,stage,correct,needs_review,reached_llm,latency_ms,tags,raw_description\n");
        for (ItemResult r : results) {
            csv.append(csv(r.item().id()))
                    .append(',')
                    .append(csv(r.item().group()))
                    .append(',')
                    .append(r.seenMerchant())
                    .append(',')
                    .append(r.item().expected())
                    .append(',')
                    .append(r.answered() ? r.predicted().name() : "UNRESOLVED")
                    .append(',')
                    .append(r.stage())
                    .append(',')
                    .append(r.correct())
                    .append(',')
                    .append(r.needsReview())
                    .append(',')
                    .append(r.reachedLlm())
                    .append(',')
                    .append(r.latencyMillis())
                    .append(',')
                    .append(csv(String.join(";", r.item().tags().stream().sorted().toList())))
                    .append(',')
                    .append(csv(r.item().rawDescription()))
                    .append('\n');
        }
        return csv.toString();
    }

    private String confusionCsv(int[][] confusion) {
        StringBuilder csv = new StringBuilder("expected \\ predicted");
        for (Category category : Category.values()) {
            csv.append(',').append(category);
        }
        csv.append(",UNRESOLVED\n");
        for (Category expected : Category.values()) {
            csv.append(expected);
            for (int count : confusion[expected.ordinal()]) {
                csv.append(',').append(count);
            }
            csv.append('\n');
        }
        return csv.toString();
    }

    /** The largest off-diagonal cells as {expected, predicted, count}. */
    private List<String[]> topConfusions(int[][] confusion) {
        List<int[]> cells = new ArrayList<>();
        for (int expected = 0; expected < confusion.length; expected++) {
            for (int predicted = 0; predicted < confusion[expected].length; predicted++) {
                if (predicted != expected && confusion[expected][predicted] > 0) {
                    cells.add(new int[] {expected, predicted, confusion[expected][predicted]});
                }
            }
        }
        cells.sort(
                Comparator.<int[]>comparingInt(cell -> -cell[2])
                        .thenComparingInt(cell -> cell[0])
                        .thenComparingInt(cell -> cell[1]));
        return cells.stream()
                .limit(TOP_CONFUSIONS)
                .map(
                        cell ->
                                new String[] {
                                    Category.values()[cell[0]].name(),
                                    cell[1] == MetricsCalculator.UNRESOLVED
                                            ? "UNRESOLVED"
                                            : Category.values()[cell[1]].name(),
                                    String.valueOf(cell[2])
                                })
                .toList();
    }

    private static void row(StringBuilder md, String label, Rate rate) {
        md.append("| ")
                .append(label)
                .append(" | ")
                .append(rate.total() == 0 ? "n/a" : percent(rate.value()))
                .append(" | ")
                .append(
                        rate.total() == 0
                                ? ""
                                : percent(rate.low()) + " to " + percent(rate.high()))
                .append(" | ")
                .append(count(rate))
                .append(" |\n");
    }

    private static String cell(Rate rate) {
        return rate.total() == 0
                ? "n/a"
                : "%s (%s to %s)"
                        .formatted(
                                percent(rate.value()), percent(rate.low()), percent(rate.high()));
    }

    private static String count(Rate rate) {
        return rate.successes() + "/" + rate.total();
    }

    private static String percent(double value) {
        return String.format(Locale.ROOT, "%.0f%%", 100 * value);
    }

    private static String csv(String text) {
        return text.contains(",") || text.contains("\"") || text.contains("\n")
                ? "\"" + text.replace("\"", "\"\"") + "\""
                : text;
    }
}
