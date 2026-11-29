package com.medj.ai_bank_statement_analyzer.governance.adapter.out.persistence;

import com.medj.ai_bank_statement_analyzer.governance.UserDirectory;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import java.util.Locale;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcUserDirectory implements UserDirectory {

    private final JdbcClient jdbc;

    JdbcUserDirectory(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UserId create(String email, String passwordHash) {
        long id =
                jdbc.sql(
                                "INSERT INTO app_user (email, password_hash) VALUES (:email, :hash) RETURNING id")
                        .param("email", normalize(email))
                        .param("hash", passwordHash)
                        .query(Long.class)
                        .single();
        return new UserId(id);
    }

    @Override
    public Optional<UserId> findByEmail(String email) {
        return jdbc.sql("SELECT id FROM app_user WHERE email = :email")
                .param("email", normalize(email))
                .query(Long.class)
                .optional()
                .map(UserId::new);
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
