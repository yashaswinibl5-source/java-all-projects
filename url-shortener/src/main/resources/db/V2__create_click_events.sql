CREATE TABLE click_events (
                              id BIGSERIAL PRIMARY KEY,
                              short_code VARCHAR(16) NOT NULL,
                              clicked_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                              ip_hash VARCHAR(64),
                              user_agent TEXT,
                              referer TEXT
);

CREATE INDEX idx_click_events_code_time ON click_events (short_code, clicked_at);