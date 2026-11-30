package com.medj.ai_bank_statement_analyzer.ledger.domain;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Locale;

/** Utility class for generating deduplication keys for transactions. */
public final class DedupeKey {

    private DedupeKey() {}

    /** Case, whitespace and amount-scale insensitive identity of a transaction's content. */
    /* example: 2023-01-01|100.00|CARREFOUR */
    public static String contentKey(LocalDate date, BigDecimal amount, String description) {
        String canonicalDescription =
                description.strip().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
        return date
                + "|"
                + amount.stripTrailingZeros().toPlainString()
                + "|"
                + canonicalDescription;
    }

    /**
     * Generates a unique hash for a transaction based on the ID of the account that it belongs to,
     * its content and its occurrence.
     */
    /** Occurrence is the count of identical rows within one import. */
    public static String hash(long accountId, String contentKey, int occurrence) {
        try {
            byte[] digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(
                                    (accountId + "|" + contentKey + "|" + occurrence)
                                            .getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
