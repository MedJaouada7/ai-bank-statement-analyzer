package com.medj.ai_bank_statement_analyzer.ingestion;

import static org.assertj.core.api.Assertions.assertThat;

import com.medj.ai_bank_statement_analyzer.ingestion.domain.ExtractedPdf;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.ParsedStatement;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.StatementLayoutProfile;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.StatementTableParser;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.Word;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * One behaviour per test, using hand-built words instead of a PDF: fragment merging, wrapped lines,
 * unreadable rows, footers and text after the closing balance.
 */
class StatementTableParserTests {

    private final StatementTableParser parser =
            new StatementTableParser(StatementLayoutProfile.FRENCH_STANDARD);

    private static Word w(float x, float xEnd, float y, String text) {
        return new Word(1, x, xEnd, y, text);
    }

    /**
     * Builds a minimal page: Period, header and a 1 234,56 opening balance, then the given rows,
     * then a closing balance.
     */
    private static List<Word> page(List<Word>... bodyRows) {
        List<Word> words =
                new ArrayList<>(
                        List.of(
                                w(40, 70, 70, "Période"),
                                w(73, 75, 70, ":"),
                                w(78, 88, 70, "du"),
                                w(90, 135, 70, "01/10/2025"),
                                w(138, 148, 70, "au"),
                                w(150, 195, 70, "31/10/2025"),
                                w(40, 60, 100, "Date"),
                                w(85, 113, 100, "Valeur"),
                                w(130, 159, 100, "Libellé"),
                                w(448, 470, 100, "Débit"),
                                w(519, 545, 100, "Crédit"),
                                w(130, 161, 114, "SOLDE"),
                                w(163, 219, 114, "PRÉCÉDENT"),
                                w(221, 234, 114, "AU"),
                                w(236, 281, 114, "30/09/2025"),
                                w(510, 515, 114, "1"),
                                w(517, 545, 114, "234,56")));
        for (List<Word> row : bodyRows) words.addAll(row);
        words.addAll(
                List.of(
                        w(130, 175, 400, "NOUVEAU"),
                        w(178, 209, 400, "SOLDE"),
                        w(510, 545, 400, "0,00")));
        return words;
    }

    private ParsedStatement parse(List<Word> words) {
        return parser.parse(new ExtractedPdf(words, Map.of(1, 842f)));
    }

    @Test
    void mergesAmountFragmentsAndUsesTheRightEdgeToPickTheColumn() {
        ParsedStatement result =
                parse(
                        page(
                                List.of(
                                        w(40, 63, 128, "05/10"),
                                        w(85, 108, 128, "05/10"),
                                        w(130, 145, 128, "VIR"),
                                        w(148, 172, 128, "SEPA"),
                                        w(440, 444, 128, "1"),
                                        w(446, 470, 128, "234,50"))));
        assertThat(result.issues()).isEmpty();
        assertThat(result.transactions())
                .singleElement()
                .satisfies(
                        t -> {
                            assertThat(t.amount()).isEqualByComparingTo("-1234.50");
                            assertThat(t.date()).isEqualTo(LocalDate.of(2025, 10, 5));
                        });
    }

    @Test
    void attachesWrappedLinesToThePreviousTransaction() {
        ParsedStatement result =
                parse(
                        page(
                                List.of(
                                        w(40, 63, 128, "07/10"),
                                        w(85, 108, 128, "07/10"),
                                        w(130, 160, 128, "UBER"),
                                        w(447, 470, 128, "9,80")),
                                List.of(w(130, 200, 140, "HELP.UBER.COM"))));
        assertThat(result.transactions())
                .singleElement()
                .satisfies(t -> assertThat(t.description()).isEqualTo("UBER HELP.UBER.COM"));
    }

    @Test
    void reportsRowsItCannotInterpretWithoutLeakingTheirText() {
        ParsedStatement result =
                parse(page(List.of(w(130, 190, 128, "MYSTERY"), w(194, 230, 128, "ROW"))));
        assertThat(result.issues())
                .singleElement()
                .satisfies(
                        i -> {
                            assertThat(i.message()).isEqualTo("Unrecognized row");
                            assertThat(i.message()).doesNotContain("MYSTERY");
                        });
    }

    @Test
    void ignoresFootersAndTextAfterTheClosingBalance() {
        List<Word> words =
                page(
                        List.of(
                                w(40, 63, 128, "07/10"),
                                w(85, 108, 128, "07/10"),
                                w(130, 160, 128, "UBER"),
                                w(447, 470, 128, "9,80")));
        words.add(w(148, 300, 812, "footer text"));
        words.add(w(130, 300, 420, "Legal notice after the closing balance"));
        assertThat(parse(words).issues()).isEmpty();
    }
}
