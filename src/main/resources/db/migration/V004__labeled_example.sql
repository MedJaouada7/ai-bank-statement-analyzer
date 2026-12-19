CREATE TABLE labeled_example (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id                BIGINT REFERENCES app_user (id) ON DELETE CASCADE,   -- NULL = shared seed example
    category               category_code NOT NULL,
    merchant_name          TEXT,
    normalized_description TEXT          NOT NULL,
    embedding              vector(768)   NOT NULL,
    embedding_model        TEXT          NOT NULL,
    CONSTRAINT uq_labeled_example
        UNIQUE NULLS NOT DISTINCT (user_id, normalized_description, embedding_model)
);

-- Approximate nearest-neighbor index, cosine distance.
CREATE INDEX ix_labeled_example_embedding ON labeled_example USING hnsw (embedding vector_cosine_ops);