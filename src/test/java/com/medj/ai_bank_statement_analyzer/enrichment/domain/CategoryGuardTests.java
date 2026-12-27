package com.medj.ai_bank_statement_analyzer.enrichment.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import org.junit.jupiter.api.Test;

class CategoryGuardTests {

    @Test
    void aCardDebitCannotBeACashWithdrawalFeesOrIncome() {
        assertThat(CategoryGuard.allowed(PaymentChannel.CARD, false))
                .doesNotContain(Category.CASH_WITHDRAWAL, Category.FEES, Category.INCOME);
    }

    @Test
    void anAtmPaymentCanBeACashWithdrawal() {
        assertThat(CategoryGuard.allowed(PaymentChannel.ATM, false))
                .contains(Category.CASH_WITHDRAWAL);
    }

    @Test
    void theFeeChannelCanBeFees() {
        assertThat(CategoryGuard.allowed(PaymentChannel.FEE, false)).contains(Category.FEES);
    }

    @Test
    void moneyInCanBeIncomeButNotACashWithdrawalOrFeesOnACard() {
        assertThat(CategoryGuard.allowed(PaymentChannel.CARD, true))
                .contains(Category.INCOME)
                .doesNotContain(Category.CASH_WITHDRAWAL, Category.FEES);
    }

    @Test
    void anUnknownChannelCannotBeACashWithdrawalOrFees() {
        assertThat(CategoryGuard.allowed(PaymentChannel.UNKNOWN, false))
                .doesNotContain(Category.CASH_WITHDRAWAL, Category.FEES);
    }

    @Test
    void otherIsAllowedWhateverTheChannelAndDirection() {
        for (PaymentChannel channel : PaymentChannel.values()) {
            assertThat(CategoryGuard.isAllowed(Category.OTHER, channel, true)).isTrue();
            assertThat(CategoryGuard.isAllowed(Category.OTHER, channel, false)).isTrue();
        }
    }
}
