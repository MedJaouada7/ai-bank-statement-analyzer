package com.medj.ai_bank_statement_analyzer.governance.adapter.security;

import com.medj.ai_bank_statement_analyzer.governance.UserDirectory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Initializes a development user for testing. */
@Component
class DevUserInitializer implements ApplicationRunner {

    private final UserDirectory users;

    DevUserInitializer(UserDirectory users) {
        this.users = users;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.findByEmail(FixedCurrentUser.DEV_EMAIL).isEmpty()) {
            users.create(
                    FixedCurrentUser.DEV_EMAIL,
                    "login-disabled"); // real hashing arrives with JWT login
        }
    }
}
