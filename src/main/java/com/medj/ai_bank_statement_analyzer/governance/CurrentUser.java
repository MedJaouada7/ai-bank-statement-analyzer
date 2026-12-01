package com.medj.ai_bank_statement_analyzer.governance;

import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;

/** Published API of the governance module. */
public interface CurrentUser {
    UserId id();
}
