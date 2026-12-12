CREATE TABLE users (
                       id BIGSERIAL PRIMARY KEY,
                       name VARCHAR(100) NOT NULL,
                       email VARCHAR(255) NOT NULL UNIQUE,
                       password_hash VARCHAR(255) NOT NULL,
                       created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE refresh_tokens (
                                id BIGSERIAL PRIMARY KEY,
                                user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                                token VARCHAR(255) NOT NULL UNIQUE,
                                expires_at TIMESTAMPTZ NOT NULL,
                                revoked BOOLEAN NOT NULL DEFAULT FALSE,
                                created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE groups (
                        id BIGSERIAL PRIMARY KEY,
                        name VARCHAR(120) NOT NULL,
                        created_by BIGINT NOT NULL REFERENCES users(id),
                        created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE group_members (
                               group_id BIGINT NOT NULL REFERENCES groups(id) ON DELETE CASCADE,
                               user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                               joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                               PRIMARY KEY (group_id, user_id)
);

CREATE TABLE expenses (
                          id BIGSERIAL PRIMARY KEY,
                          group_id BIGINT NOT NULL REFERENCES groups(id) ON DELETE CASCADE,
                          paid_by BIGINT NOT NULL REFERENCES users(id),
                          description VARCHAR(255) NOT NULL,
                          amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
                          split_type VARCHAR(20) NOT NULL,
                          created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE expense_splits (
                                id BIGSERIAL PRIMARY KEY,
                                expense_id BIGINT NOT NULL REFERENCES expenses(id) ON DELETE CASCADE,
                                user_id BIGINT NOT NULL REFERENCES users(id),
                                share_amount NUMERIC(12, 2) NOT NULL CHECK (share_amount >= 0),
                                UNIQUE (expense_id, user_id)
);

CREATE TABLE settlements (
                             id BIGSERIAL PRIMARY KEY,
                             group_id BIGINT NOT NULL REFERENCES groups(id) ON DELETE CASCADE,
                             payer_id BIGINT NOT NULL REFERENCES users(id),
                             payee_id BIGINT NOT NULL REFERENCES users(id),
                             amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
                             settled_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                             CHECK (payer_id <> payee_id)
);

CREATE INDEX idx_expenses_group_id ON expenses (group_id);
CREATE INDEX idx_expense_splits_user_id ON expense_splits (user_id);
CREATE INDEX idx_settlements_group_id ON settlements (group_id);