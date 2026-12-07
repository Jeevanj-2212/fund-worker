-- V1 — initial schema.
--
-- Flyway from the very first commit, deliberately: ddl-auto=update cannot express a
-- rename, never drops anything, and leaves the schema as whatever Hibernate inferred
-- rather than something reviewed. It was a standing criticism of the previous project.
--
-- fund-worker owns these migrations. fund-api runs with Flyway disabled, because two
-- services sharing a database must have exactly one schema owner or they race on startup.

CREATE EXTENSION IF NOT EXISTS vector;

-- ─────────────────────────────────────────────────────────────────────────────
-- schemes — the catalogue, loaded from AMFI's official NAVAll.txt (~14,493 active
-- schemes). AMFI is used rather than MFAPI's /mf list for two reasons: it ships
-- `plan` and `option` as their own columns, so no parsing of inconsistent name
-- strings is needed, and it lists only currently active schemes.
-- ─────────────────────────────────────────────────────────────────────────────
CREATE TABLE schemes (
    scheme_code      INTEGER      PRIMARY KEY,
    scheme_name      TEXT         NOT NULL,
    base_name        TEXT         NOT NULL,   -- name with plan/option stripped; joins Direct <-> Regular twins
    plan             VARCHAR(10)  NOT NULL,   -- DIRECT | REGULAR
    option           VARCHAR(10)  NOT NULL,   -- GROWTH | IDCW
    fund_house       TEXT,
    category         TEXT,                    -- enables peer comparison without a second data source
    isin             VARCHAR(20),
    latest_nav       NUMERIC(14, 5),
    latest_nav_date  DATE,
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_schemes_name   ON schemes (lower(scheme_name));  -- backs ILIKE search
CREATE INDEX idx_schemes_base   ON schemes (base_name, plan);     -- backs Direct-vs-Regular lookup
CREATE INDEX idx_schemes_cat    ON schemes (category);            -- backs peer ranking

-- ─────────────────────────────────────────────────────────────────────────────
-- scheme_nav — historical NAV, from MFAPI (the only source with history; AMFI's
-- bulk file carries one day only). Fetched LAZILY, per scheme a user actually asks
-- about: all 14,493 schemes x ~3,400 points would be ~49 million rows for data
-- nobody would read.
--
-- NUMERIC, never double precision. This is money.
-- ─────────────────────────────────────────────────────────────────────────────
CREATE TABLE scheme_nav (
    scheme_code  INTEGER        NOT NULL REFERENCES schemes (scheme_code) ON DELETE CASCADE,
    nav_date     DATE           NOT NULL,
    nav          NUMERIC(14, 5) NOT NULL,
    PRIMARY KEY (scheme_code, nav_date)   -- makes a re-fetch idempotent via upsert
);

CREATE INDEX idx_nav_code_date ON scheme_nav (scheme_code, nav_date DESC);

-- ─────────────────────────────────────────────────────────────────────────────
-- analysis_jobs — the async state machine. Without this table the 202 response
-- hands the client a jobId with nothing to poll, which was a real defect in the
-- previous project.
-- ─────────────────────────────────────────────────────────────────────────────
CREATE TYPE job_status AS ENUM ('QUEUED', 'PROCESSING', 'COMPLETED', 'FAILED', 'DEAD_LETTERED');

CREATE TABLE analysis_jobs (
    job_id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    portfolio_hash  CHAR(64)    NOT NULL,   -- sha256 of the sorted scheme-code set = the cache key
    scheme_codes    INTEGER[]   NOT NULL,
    status          job_status  NOT NULL DEFAULT 'QUEUED',
    attempt_count   INTEGER     NOT NULL DEFAULT 0,   -- written by the DLT handler, unlike last time
    error_message   TEXT,
    result          JSONB,                            -- the serialized response; JSONB so the shape can grow
    requested_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    started_at      TIMESTAMPTZ,
    completed_at    TIMESTAMPTZ
);

CREATE INDEX idx_jobs_hash_status ON analysis_jobs (portfolio_hash, status);
CREATE INDEX idx_jobs_requested   ON analysis_jobs (requested_at DESC);  -- backs the retention sweep
