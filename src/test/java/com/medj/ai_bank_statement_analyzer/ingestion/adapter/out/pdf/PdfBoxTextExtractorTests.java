package com.medj.ai_bank_statement_analyzer.ingestion.adapter.out.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medj.ai_bank_statement_analyzer.ingestion.domain.ExtractedPdf;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.Word;
import com.medj.ai_bank_statement_analyzer.shared.error.BusinessRuleException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class PdfBoxTextExtractorTests {

    private final PdfBoxTextExtractor extractor = new PdfBoxTextExtractor();

    @Test
    void extractsWordsAndPageHeightsFromTheSampleStatement() throws IOException {
        byte[] pdf =
                new ClassPathResource("statements/statement_layout_a_2025-10.pdf")
                        .getContentAsByteArray();
        ExtractedPdf result = extractor.extract(pdf);
        assertThat(result.pageHeights()).hasSize(2);
        assertThat(result.words()).extracting(Word::text).contains("RELEVÉ", "Débit", "Crédit");
    }

    @Test
    void rejectsFilesThatAreNotPdfs() {
        assertThatThrownBy(() -> extractor.extract("hello".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("not a PDF");
    }
}
