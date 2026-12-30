-- V2 — make `schemes` able to hold what AMFI actually publishes.
--
-- V1 was written from a sample of the AMFI file and assumed:
--     plan    VARCHAR(10) NOT NULL   -- DIRECT | REGULAR
--     option  VARCHAR(10) NOT NULL   -- GROWTH | IDCW
--
-- The full file (14,573 rows, examined 2026-12-30) disagrees on both counts:
--
--   * 5,708 rows (39%) have an EMPTY plan field, and their scheme name does not
--     mention Direct or Regular either -- e.g. six separate scheme codes all named
--     "ICICI Prudential Corporate Bond Fund" with plan and option both blank.
--     So plan simply cannot be NOT NULL.
--
--   * `option` has 300+ distinct spellings, the longest 85 characters:
--     "Investment Provident Fund and Trust-Income Distribution cum capital withdrawal option".
--     VARCHAR(10) would reject most of them.
--
-- V1 is not edited: its checksum is recorded in flyway_schema_history, and changing
-- an applied migration stops the application booting. A change is always a new file.

ALTER TABLE schemes ALTER COLUMN plan DROP NOT NULL;
ALTER TABLE schemes ALTER COLUMN plan TYPE VARCHAR(16);

-- `option` is replaced rather than widened, for two reasons: one column cannot hold
-- both the raw text and a normalised value, and `option` is awkward enough as an
-- identifier that losing it is a small mercy.
ALTER TABLE schemes DROP COLUMN option;

-- The original string, kept verbatim so nothing AMFI said is thrown away.
ALTER TABLE schemes ADD COLUMN option_raw TEXT;

-- The normalised bucket the application actually reasons about.
--   GROWTH | IDCW | OTHER | NULL
-- Growth vs IDCW is the distinction that matters: an IDCW plan pays out, so its NAV
-- understates total return and its CAGR is not comparable to a Growth plan's.
ALTER TABLE schemes ADD COLUMN option_type VARCHAR(16);

CREATE INDEX idx_schemes_plan_option ON schemes (plan, option_type);

COMMENT ON COLUMN schemes.plan IS
    'DIRECT | REGULAR | NULL. Null for the ~39% of AMFI rows that publish no plan. '
    'Task 3.5 (Direct-vs-Regular comparison) can only run where this is known.';
COMMENT ON COLUMN schemes.option_raw IS
    'AMFI''s original option string, 300+ variants, up to 85 chars.';
COMMENT ON COLUMN schemes.option_type IS
    'GROWTH | IDCW | OTHER | NULL — normalised from option_raw.';
