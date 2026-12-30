package com.fundadvisor.fund_worker.catalogue;

/**
 * Direct or Regular. The distinction is worth real money: a Regular plan pays the
 * distributor a trail commission out of the fund's assets, so the same portfolio returns
 * less. Measured on Parag Parikh Flexi Cap: 12.51% (Direct) against 11.66% (Regular) over
 * five years — Rs 6,738 per Rs 1,00,000.
 *
 * <p>Deliberately not an enum column with NOT NULL: AMFI publishes no plan at all for about
 * 39% of rows, so null is a real and common value. See V2__relax_scheme_plan_and_option.sql.
 */
public enum Plan {
    DIRECT,
    REGULAR;

    /** @return the plan, or null when AMFI gives nothing usable. Null means unknown, not absent. */
    public static Plan from(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String s = raw.toLowerCase();
        if (s.contains("direct")) {
            return DIRECT;
        }
        if (s.contains("regular")) {
            return REGULAR;
        }
        return null;
    }
}
