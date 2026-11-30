package com.medj.ai_bank_statement_analyzer.ingestion.adapter.out.pdf;

import com.medj.ai_bank_statement_analyzer.ingestion.application.port.out.PdfTextExtractorPort;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.ExtractedPdf;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.Word;
import com.medj.ai_bank_statement_analyzer.shared.error.BusinessRuleException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.springframework.stereotype.Component;

/** Extracts text and the height of each page from a PDF file using Apache PDFBox. */
@Component
class PdfBoxTextExtractor implements PdfTextExtractorPort {

    private static final int MAX_PAGES = 50;

    @Override
    public ExtractedPdf extract(byte[] content) {
        if (content.length < 5
                || content[0] != '%'
                || content[1] != 'P'
                || content[2] != 'D'
                || content[3] != 'F') {
            throw new BusinessRuleException("The file is not a PDF");
        }
        try (PDDocument document = Loader.loadPDF(content)) {
            if (document.isEncrypted()) {
                throw new BusinessRuleException("Password-protected PDFs are not supported");
            }
            if (document.getNumberOfPages() > MAX_PAGES) {
                throw new BusinessRuleException(
                        "The PDF has more than %d pages".formatted(MAX_PAGES));
            }
            WordCollector collector = new WordCollector();
            collector.getText(document);
            if (collector.words.isEmpty()) {
                throw new BusinessRuleException(
                        "The PDF has no extractable text. Scanned PDFs are not supported");
            }
            Map<Integer, Float> heights = new HashMap<>();
            for (int i = 0; i < document.getNumberOfPages(); i++) {
                heights.put(i + 1, document.getPage(i).getMediaBox().getHeight());
            }
            return new ExtractedPdf(List.copyOf(collector.words), heights);
        } catch (InvalidPasswordException e) {
            throw new BusinessRuleException("Password-protected PDFs are not supported");
        } catch (IOException e) {
            throw new BusinessRuleException("The PDF could not be read");
        }
    }

    private static final class WordCollector extends PDFTextStripper {

        final List<Word> words = new ArrayList<>();

        WordCollector() throws IOException {
            setSortByPosition(true);
        }

        @Override
        protected void writeString(String text, List<TextPosition> positions) {
            StringBuilder word = new StringBuilder();
            float x0 = 0, x1 = 0, y = 0;
            for (TextPosition p : positions) {
                String u = p.getUnicode();
                if (isBlank(u)) {
                    if (word.length() > 0) {
                        words.add(new Word(getCurrentPageNo(), x0, x1, y, word.toString()));
                        word.setLength(0);
                    }
                    continue;
                }
                if (word.length() == 0) {
                    x0 = p.getXDirAdj();
                    y = p.getYDirAdj();
                }
                word.append(u);
                x1 = p.getXDirAdj() + p.getWidthDirAdj();
            }
            if (word.length() > 0) {
                words.add(new Word(getCurrentPageNo(), x0, x1, y, word.toString()));
            }
        }

        // String.isBlank() does not treat no-break spaces as blank, but statements use them in
        // amounts
        private static boolean isBlank(String u) {
            return u == null
                    || u.isBlank()
                    || u.equals("\u00A0")
                    || u.equals("\u202F")
                    || u.equals("\u2007")
                    || u.equals("\u2009");
        }
    }
}
