package com.medj.ai_bank_statement_analyzer.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medj.ai_bank_statement_analyzer.ingestion.domain.AmountParser;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.AmountParser.DecimalStyle;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AmountParserTests {

    @ParameterizedTest(name = "{0} [{1}] -> {2}")
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
            1234.56      | AUTO  | 1234.56
            1 234,56     | AUTO  | 1234.56
            1.234,56     | AUTO  | 1234.56
            1,234.56     | AUTO  | 1234.56
            -42,30       | AUTO  | -42.30
            42,30-       | AUTO  | -42.30
            (42,30)      | AUTO  | -42.30
            +10,00       | AUTO  | 10.00
            € 12,50      | AUTO  | 12.50
            1.234.567    | AUTO  | 1234567
            1,234        | COMMA | 1.234
            1,234        | DOT   | 1234
            ,50          | COMMA | 0.50
            """)
    void parses(String raw, DecimalStyle style, BigDecimal expected) {
        assertThat(AmountParser.parse(raw, style)).isEqualByComparingTo(expected);
    }

    @Test
    void acceptsNoBreakSpacesAsThousandsSeparators() {
        assertThat(AmountParser.parse("1\u00A0234,56", DecimalStyle.AUTO))
                .isEqualByComparingTo("1234.56");
        assertThat(AmountParser.parse("1\u202F234,56", DecimalStyle.AUTO))
                .isEqualByComparingTo("1234.56");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "1,234", "1,23,456", "12.34.5", "--5", "12-34"})
    void rejectsInvalidOrAmbiguousAmounts(String raw) {
        assertThatThrownBy(() -> AmountParser.parse(raw, DecimalStyle.AUTO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void wrongExplicitStyleIsRejectedInsteadOfMisread() {
        assertThatThrownBy(() -> AmountParser.parse("1234.56", DecimalStyle.COMMA))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
