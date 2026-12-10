CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    full_name     VARCHAR(100) NOT NULL,
    email         VARCHAR(150) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE accounts (
    id             BIGSERIAL PRIMARY KEY,
    account_number VARCHAR(34)  NOT NULL UNIQUE,
    owner_id       BIGINT       NOT NULL REFERENCES users (id),
    currency       VARCHAR(3)   NOT NULL,
    balance        NUMERIC(19, 2) NOT NULL DEFAULT 0 CHECK (balance >= 0),
    version        BIGINT       NOT NULL DEFAULT 0,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_accounts_owner ON accounts (owner_id);

CREATE TABLE transactions (
    id                BIGSERIAL PRIMARY KEY,
    reference         VARCHAR(36)  NOT NULL UNIQUE,
    type              VARCHAR(20)  NOT NULL,
    status            VARCHAR(20)  NOT NULL,
    amount            NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    currency          VARCHAR(3)   NOT NULL,
    source_account_id BIGINT REFERENCES accounts (id),
    target_account_id BIGINT REFERENCES accounts (id),
    description       VARCHAR(255),
    risk_score        INT          NOT NULL DEFAULT 0,
    risk_level        VARCHAR(10)  NOT NULL DEFAULT 'LOW',
    risk_reasons      VARCHAR(500),
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_tx_source_created ON transactions (source_account_id, created_at DESC);
CREATE INDEX idx_tx_target_created ON transactions (target_account_id, created_at DESC);
