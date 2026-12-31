package com.medj.ai_bank_statement_analyzer.evaluation.application;

import com.medj.ai_bank_statement_analyzer.evaluation.domain.EvalItem;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.Split;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Loads seed.jsonl, validation.jsonl and test.jsonl from a dataset directory. */
final class DatasetLoader {

    private DatasetLoader() {}

    /**
     * Loads the three files.
     *
     * @param directory the dataset directory, for example {@code eval/datasets/v1}
     * @return the items of each split, in file order
     * @throws IllegalArgumentException if a file is missing
     */
    static Map<Split, List<EvalItem>> load(Path directory) {
        Map<Split, List<EvalItem>> dataset = new EnumMap<>(Split.class);
        for (Split split : Split.values()) {
            Path file = directory.resolve(split.directoryName() + ".jsonl");
            try (InputStream in = Files.newInputStream(file)) {
                dataset.put(split, EvalDatasetParser.parse(in, split));
            } catch (NoSuchFileException e) {
                throw new IllegalArgumentException("Missing dataset file " + file);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return dataset;
    }
}
