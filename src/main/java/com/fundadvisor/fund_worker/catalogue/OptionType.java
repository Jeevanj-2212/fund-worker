package com.fundadvisor.fund_worker.catalogue;

/**
 * Growth or IDCW, normalised from AMFI's 300+ spellings of the option field.
 *
 * <p>The distinction matters for correctness, not presentation. An IDCW plan periodically pays
 * money out, which drops its NAV. So an IDCW scheme's NAV series understates total return, and a
 * CAGR computed from it is <strong>not comparable</strong> to a Growth plan's. Comparing the two
 * would make every IDCW fund look worse than it is.
 *
 * <p>AMFI's raw values range from "Growth" to
 * "Payout of Income Distribution cum capital withdrawal option" (and "IDWC Option", a typo that
 * appears twice). IDCW is the modern name for what used to be called Dividend, so both map here.
 */
public enum OptionType {
    GROWTH,
    IDCW,
    OTHER;

    /** @return the bucket, or null when AMFI gives nothing. */
    public static OptionType from(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String s = raw.toLowerCase();

        // Checked first: "Discontinued Growth" and "Retail Plan Growth" are still Growth,
        // but anything mentioning a payout is not.
        if (s.contains("idcw") || s.contains("idwc")           // AMFI's own typo, twice
                || s.contains("dividend")                       // the pre-2021 name
                || s.contains("income distribution")            // the full regulatory phrase
                || s.contains("payout") || s.contains("reinvest")) {
            return IDCW;
        }
        if (s.contains("growth") || s.contains("cumulative")) {
            return GROWTH;
        }
        return OTHER;   // Bonus, Unclaimed Redemption, Defined Maturity Date, and friends
    }
}
