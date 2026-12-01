package com.medj.ai_bank_statement_analyzer.ingestion.adapter.out.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.ParsedStatement;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.StatementLayoutProfile;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.StatementTableParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * Parses the generated sample PDF and compares the result with the generator's ground-truth JSON.
 */
class GoldenStatementParsingTests {

    @Test
    void parsedStatementMatchesTheGeneratorGroundTruth() throws IOException {
        byte[] pdf =
                new ClassPathResource("statements/statement_layout_a_2025-10.pdf")
                        .getContentAsByteArray();
        String json =
                new ClassPathResource("statements/statement_layout_a_2025-10.expected.json")
                        .getContentAsString(StandardCharsets.UTF_8);

        ParsedStatement parsed =
                new StatementTableParser(StatementLayoutProfile.FRENCH_STANDARD)
                        .parse(new PdfBoxTextExtractor().extract(pdf));

        assertThat(parsed.issues()).isEmpty();
        assertThat(parsed.openingBalance())
                .isEqualByComparingTo(JsonPath.<String>read(json, "$.statement.opening_balance"));
        assertThat(parsed.closingBalance())
                .isEqualByComparingTo(JsonPath.<String>read(json, "$.statement.closing_balance"));
        assertThat(parsed.printedTotalDebits())
                .isEqualByComparingTo(JsonPath.<String>read(json, "$.statement.total_debits"));

        List<String> amounts = JsonPath.read(json, "$.transactions[*].amount");
        List<String> descriptions = JsonPath.read(json, "$.transactions[*].raw_description");
        List<String> dates = JsonPath.read(json, "$.transactions[*].date");
        assertThat(parsed.transactions()).hasSize(amounts.size());
        for (int i = 0; i < amounts.size(); i++) {
            assertThat(parsed.transactions().get(i).amount()).isEqualByComparingTo(amounts.get(i));
            assertThat(parsed.transactions().get(i).description()).isEqualTo(descriptions.get(i));
            assertThat(parsed.transactions().get(i).date())
                    .isEqualTo(LocalDate.parse(dates.get(i)));
        }
    }
}
