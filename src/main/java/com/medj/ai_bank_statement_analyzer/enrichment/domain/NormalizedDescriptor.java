package com.medj.ai_bank_statement_analyzer.enrichment.domain;

public record NormalizedDescriptor(String raw, String key, PaymentChannel channel) {}
