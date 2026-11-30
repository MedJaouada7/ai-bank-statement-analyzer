package com.medj.ai_bank_statement_analyzer.shared.error;

/**
 * The request is valid, but it conflicts with the current state (for example, the same file
 * imported twice).
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
