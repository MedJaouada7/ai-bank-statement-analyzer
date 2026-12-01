package com.medj.ai_bank_statement_analyzer.ingestion.domain;

/** Represents an issue found during the parsing of a bank statement. */
public record ParseIssue(int page, int y, String message) {} // never contains statement text
