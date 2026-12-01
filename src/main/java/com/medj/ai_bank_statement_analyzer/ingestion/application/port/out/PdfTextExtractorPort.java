package com.medj.ai_bank_statement_analyzer.ingestion.application.port.out;

import com.medj.ai_bank_statement_analyzer.ingestion.domain.ExtractedPdf;

public interface PdfTextExtractorPort {
    ExtractedPdf extract(
            byte[] pdf); // BusinessRuleException for non-PDF, encrypted or text-less files
}
