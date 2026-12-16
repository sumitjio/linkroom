CREATE TABLE accounts (
    email VARCHAR(254) PRIMARY KEY,
    display_name VARCHAR(60) NOT NULL,
    password_hash VARCHAR(100) NOT NULL
);

CREATE TABLE links (
    code VARCHAR(32) PRIMARY KEY,
    owner_email VARCHAR(254) NOT NULL REFERENCES accounts(email),
    title VARCHAR(100) NOT NULL,
    destination VARCHAR(2048) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    clicks BIGINT NOT NULL DEFAULT 0 CHECK (clicks >= 0)
);

CREATE INDEX links_owner_created_idx ON links(owner_email, created_at DESC);

CREATE TABLE link_daily (
    code VARCHAR(32) NOT NULL REFERENCES links(code) ON DELETE CASCADE,
    redirect_day DATE NOT NULL,
    clicks BIGINT NOT NULL CHECK (clicks > 0),
    PRIMARY KEY (code, redirect_day)
);
