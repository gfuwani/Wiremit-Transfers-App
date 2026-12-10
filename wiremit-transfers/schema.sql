-- Wiremit Transfers Service - PostgreSQL Schema
-- Task 1: Database

CREATE TABLE IF NOT EXISTS customers (
    id          BIGSERIAL PRIMARY KEY,
    full_name   VARCHAR(150) NOT NULL,
    email       VARCHAR(255) NOT NULL UNIQUE,
    phone       VARCHAR(40)  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS recipients (
    id               BIGSERIAL PRIMARY KEY,
    customer_id      BIGINT       NOT NULL REFERENCES customers(id) ON DELETE CASCADE,
    full_name        VARCHAR(150) NOT NULL,
    phone_or_account VARCHAR(100) NOT NULL,
    country          VARCHAR(80)  NOT NULL DEFAULT 'Zimbabwe',
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    -- Composite unique key allows transfers to enforce that recipient belongs to customer at DB level too
    CONSTRAINT uq_recipients_id_customer UNIQUE (id, customer_id)
);

CREATE TABLE IF NOT EXISTS transfers (
    id           BIGSERIAL PRIMARY KEY,
    customer_id  BIGINT         NOT NULL REFERENCES customers(id) ON DELETE RESTRICT,
    recipient_id BIGINT         NOT NULL REFERENCES recipients(id) ON DELETE RESTRICT,
    amount       NUMERIC(10, 2) NOT NULL CHECK (amount >= 10.00 AND amount <= 1000.00),
    fee          NUMERIC(10, 2) NOT NULL CHECK (fee >= 2.00),
    total        NUMERIC(10, 2) NOT NULL CHECK (total = amount + fee),
    status       VARCHAR(20)    NOT NULL DEFAULT 'PENDING'
                 CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'CANCELLED')),
    created_at   TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_transfers_recipient_belongs_to_customer
        FOREIGN KEY (recipient_id, customer_id) REFERENCES recipients(id, customer_id)
);

CREATE INDEX IF NOT EXISTS idx_recipients_customer_id
    ON recipients (customer_id);

CREATE INDEX IF NOT EXISTS idx_transfers_customer_created_at
    ON transfers (customer_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_transfers_status_created_at
    ON transfers (status, created_at);
