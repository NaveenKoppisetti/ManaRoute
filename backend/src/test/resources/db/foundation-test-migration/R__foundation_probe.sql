CREATE TABLE IF NOT EXISTS foundation_probe (
    id BIGINT PRIMARY KEY
);

INSERT INTO foundation_probe (id) VALUES (1) ON CONFLICT (id) DO NOTHING;
