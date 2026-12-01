package com.medj.ai_bank_statement_analyzer.governance;

import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import java.util.Optional;

public interface UserDirectory {
    UserId create(String email, String passwordHash); // DuplicateKeyException if the email exists

    Optional<UserId> findByEmail(String email);
}
