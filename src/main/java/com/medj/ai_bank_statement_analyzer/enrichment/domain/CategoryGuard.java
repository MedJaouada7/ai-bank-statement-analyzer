package com.medj.ai_bank_statement_analyzer.enrichment.domain;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Deterministic limits on which categories a transaction can have, whatever a model says.
 *
 * <p>The limits come from facts the normalizer already extracted: the payment channel and the
 * direction of the money. Cash withdrawals only happen at an ATM, bank fees only come through the
 * fee channel, and income is only money coming in.
 */
public final class CategoryGuard {

    private CategoryGuard() {}

    /**
     * Tells whether a category is possible for a transaction.
     *
     * @param category the category to check
     * @param channel how the transaction was paid
     * @param moneyIn true for a credit, false for a debit
     * @return true if the category is possible
     */
    public static boolean isAllowed(Category category, PaymentChannel channel, boolean moneyIn) {
        return switch (category) {
            case CASH_WITHDRAWAL -> channel == PaymentChannel.ATM;
            case FEES -> channel == PaymentChannel.FEE;
            case INCOME -> moneyIn;
            default -> true;
        };
    }

    /**
     * Lists the categories that are possible for a transaction. {@link Category#OTHER} is always
     * included, so the model always has a way out.
     *
     * @param channel how the transaction was paid
     * @param moneyIn true for a credit, false for a debit
     * @return the allowed categories, in declaration order
     */
    public static Set<Category> allowed(PaymentChannel channel, boolean moneyIn) {
        EnumSet<Category> allowed = EnumSet.noneOf(Category.class);
        for (Category category : Category.values()) {
            if (isAllowed(category, channel, moneyIn)) {
                allowed.add(category);
            }
        }
        return Collections.unmodifiableSet(allowed);
    }
}
