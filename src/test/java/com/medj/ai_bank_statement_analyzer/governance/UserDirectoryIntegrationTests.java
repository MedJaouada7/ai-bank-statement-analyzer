package com.medj.ai_bank_statement_analyzer.governance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.support.AbstractIntegrationTest;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;

class UserDirectoryIntegrationTests extends AbstractIntegrationTest {

    @Autowired UserDirectory users;

    // The database is shared by all tests in the same context, so every test uses its own email
    private static String uniqueEmail() {
        return UUID.randomUUID() + "@test.local";
    }

    @Test
    void createsAUserAndFindsItByEmail() {
        String email = uniqueEmail();

        UserId created = users.create(email, "hash");

        assertThat(created.value()).isPositive();
        assertThat(users.findByEmail(email)).contains(created);
    }

    @Test
    void findByEmailIsEmptyForAnUnknownEmail() {
        assertThat(users.findByEmail(uniqueEmail())).isEmpty();
    }

    @Test
    void creatingTheSameEmailTwiceThrowsDuplicateKeyException() {
        String email = uniqueEmail();
        users.create(email, "hash");

        assertThatThrownBy(() -> users.create(email, "other-hash"))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void emailsAreCaseInsensitive() {
        String email = uniqueEmail();
        UserId created = users.create(email.toUpperCase(Locale.ROOT), "hash");

        assertThat(users.findByEmail(email)).contains(created);
        assertThatThrownBy(() -> users.create(email, "x"))
                .isInstanceOf(DuplicateKeyException.class);
    }
}
