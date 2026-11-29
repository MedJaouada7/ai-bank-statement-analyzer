package com.medj.ai_bank_statement_analyzer.governance.adapter.security;

import com.medj.ai_bank_statement_analyzer.governance.CurrentUser;
import com.medj.ai_bank_statement_analyzer.governance.UserDirectory;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import org.springframework.stereotype.Component;

/** A fixed current user for development purposes. */
@Component
class FixedCurrentUser implements CurrentUser {

    static final String DEV_EMAIL = "dev@example.com";

    private final UserDirectory users;

    FixedCurrentUser(UserDirectory users) {
        this.users = users;
    }

    @Override
    public UserId id() {
        return users.findByEmail(DEV_EMAIL).orElseThrow();
    }
}
