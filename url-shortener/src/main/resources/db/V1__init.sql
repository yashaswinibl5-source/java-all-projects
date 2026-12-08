CREATE SEQUENCE url_code_seq START WITH 100000 INCREMENT BY 1;

CREATE TABLE short_urls (
                            id BIGSERIAL PRIMARY KEY,
                            short_code VARCHAR(16) NOT NULL UNIQUE,
                            original_url TEXT NOT NULL,
                            created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                            expires_at TIMESTAMPTZ
);

CREATE INDEX idx_short_urls_code ON short_urls (short_code);
