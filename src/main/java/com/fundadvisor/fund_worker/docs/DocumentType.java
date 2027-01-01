package com.fundadvisor.fund_worker.docs;

/**
 * What kind of document a corpus entry is. This is not decoration: the chunker (task 2.1) splits
 * the two on different structures, and a citation has to say which it came from.
 */
public enum DocumentType {

    /**
     * SEBI (Mutual Funds) Regulations, 1996 — one document, applies to every fund in India.
     * Numbered clauses ("Regulation 52(6)(b)"), so a citation can be precise.
     */
    REGULATION,

    /**
     * A Scheme Information Document — fund-specific, curated by hand. Covers only the schemes
     * listed against it, which is the reason the API has two coverage tiers at all.
     */
    SID
}
