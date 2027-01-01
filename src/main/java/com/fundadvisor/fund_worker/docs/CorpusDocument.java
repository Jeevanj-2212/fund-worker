package com.fundadvisor.fund_worker.docs;

import java.util.List;

/**
 * One entry in the RAG corpus, declared in {@code application.yml}.
 *
 * <p><strong>This config list is deliberate and is the one legitimate use of config in this
 * project.</strong> Everything else — all 14,573 schemes — is loaded from AMFI automatically,
 * because a hand-maintained fund list would mean most users' actual fund is absent. SIDs are the
 * exception, and the reason is recorded in {@code docs/DATA_SOURCES.md}: AMFI's
 * {@code /spages/{N}.pdf} repository serves every SID over plain HTTP, but
 * <em>the number does not say which scheme it is</em>, and the listing pages that would map them
 * are JavaScript-driven. There is no endpoint to enumerate. The alternatives were crawling
 * thousands of URLs blindly — impolite and unnecessary — or curating a set by hand. Curation won.
 *
 * <p>The honest consequence is <strong>two coverage tiers</strong>, which the API must state
 * rather than hide:
 * <ul>
 *   <li><strong>Every</strong> catalogue fund gets metrics, peer ranking and the
 *       Direct-vs-Regular check — all computed from NAV, no document needed.</li>
 *   <li><strong>Only curated funds</strong> also get cited SID findings.</li>
 * </ul>
 * A fund with no SID must read as a known limit in the response, not as a bug.
 *
 * @param id          stable key used as the citation source and as the idempotency key for
 *                    ingest. Chosen by hand, never derived from the URL — the AMFI number is an
 *                    observed pattern that may change, and a citation must not.
 * @param type        regulation or SID
 * @param title       human-readable name, shown in citations
 * @param url         where to fetch it
 * @param schemeCodes AMFI scheme codes this SID covers, so a request can be told which tier it
 *                    landed in. Empty for a REGULATION, which covers everything.
 */
public record CorpusDocument(
        String id,
        DocumentType type,
        String title,
        String url,
        List<Integer> schemeCodes
) {
    public CorpusDocument {
        schemeCodes = schemeCodes == null ? List.of() : List.copyOf(schemeCodes);
    }
}
