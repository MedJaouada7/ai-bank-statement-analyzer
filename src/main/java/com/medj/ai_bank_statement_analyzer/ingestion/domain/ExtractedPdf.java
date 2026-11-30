package com.medj.ai_bank_statement_analyzer.ingestion.domain;

import java.util.List;
import java.util.Map;

public record ExtractedPdf(List<Word> words, Map<Integer, Float> pageHeights) {}
