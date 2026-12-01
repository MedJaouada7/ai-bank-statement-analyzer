package com.medj.ai_bank_statement_analyzer.shared.error;

/**
 * The request is well-formed but violates a business rule (for example, a scanned PDF). Mapped to
 * HTTP 422.
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
