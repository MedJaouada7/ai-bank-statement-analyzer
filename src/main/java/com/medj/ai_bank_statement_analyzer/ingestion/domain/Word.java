package com.medj.ai_bank_statement_analyzer.ingestion.domain;

public record Word(int page, float x, float xEnd, float y, String text) {}
