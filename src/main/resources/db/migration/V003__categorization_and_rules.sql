-- One definition of the taxonomy for every table that stores a category
CREATE DOMAIN category_code AS TEXT
    CONSTRAINT ck_category_code CHECK (VALUE IN (
        'GROCERIES', 'DINING', 'TRANSPORT', 'FUEL', 'SHOPPING', 'UTILITIES', 'TELECOM', 'HOUSING',
        'SUBSCRIPTIONS', 'ENTERTAINMENT', 'HEALTH', 'TRAVEL', 'EDUCATION', 'INSURANCE',
        'INCOME', 'TRANSFERS', 'CASH_WITHDRAWAL', 'FEES', 'OTHER'));

CREATE TABLE transaction_categorization (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    bank_transaction_id BIGINT NOT NULL UNIQUE REFERENCES bank_transaction (id) ON DELETE CASCADE,
    category            category_code NOT NULL,
    merchant_name       TEXT,
    confidence_score    NUMERIC(4,3) CHECK (confidence_score BETWEEN 0 AND 1),
    source              TEXT NOT NULL CHECK (source IN ('RULE', 'KNN', 'LLM', 'MANUAL')),
    needs_review        BOOLEAN NOT NULL DEFAULT FALSE,
    model               TEXT,
    prompt_version      TEXT,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_categorization_needs_review
    ON transaction_categorization (bank_transaction_id) WHERE needs_review;

CREATE TABLE categorization_rule (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id       BIGINT REFERENCES app_user (id) ON DELETE CASCADE,   -- NULL = global rule
    rule_type     TEXT NOT NULL CHECK (rule_type IN ('EXACT', 'MCC', 'KEYWORD', 'REGEX')),
    match_value   TEXT NOT NULL,
    channel       TEXT CHECK (channel IN ('CARD', 'SEPA_DEBIT', 'SEPA_TRANSFER', 'ATM', 'CHEQUE', 'FEE')),
    category      category_code NOT NULL,
    merchant_name TEXT,
    priority      INT NOT NULL DEFAULT 100,                            -- the lowest number has the highest priority
    is_active     BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_categorization_rule
        UNIQUE NULLS NOT DISTINCT (user_id, rule_type, match_value, channel)
);
CREATE INDEX ix_categorization_rule_user ON categorization_rule (user_id) WHERE is_active;