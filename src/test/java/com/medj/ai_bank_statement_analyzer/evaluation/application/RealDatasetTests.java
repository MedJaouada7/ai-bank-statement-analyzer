package com.medj.ai_bank_statement_analyzer.evaluation.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.medj.ai_bank_statement_analyzer.evaluation.domain.DatasetValidator;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.EvalItem;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.Split;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RealDatasetTests {

    private static final Path DATASET = Path.of("eval", "datasets", "v1");

    @Test
    void theShippedDatasetFollowsTheRules() {
        Map<Split, List<EvalItem>> dataset = DatasetLoader.load(DATASET);
        List<EvalItem> all = dataset.values().stream().flatMap(List::stream).toList();

        assertThat(DatasetValidator.validate(all)).isEmpty();
        assertThat(dataset.get(Split.SEED)).isNotEmpty();
        assertThat(dataset.get(Split.VALIDATION)).isNotEmpty();
        assertThat(dataset.get(Split.TEST)).isNotEmpty();
    }
}
