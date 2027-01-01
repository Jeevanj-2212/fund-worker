package com.fundadvisor.fund_worker.docs;

/**
 * The text of one corpus document, page by page.
 *
 * <p>Pages are kept separate rather than concatenated into one string, because
 * <strong>a citation needs a page number</strong>. "SEBI Regulations, Regulation 52" is a weak
 * citation; "page 61" is checkable. Joining the text first throws that away irreversibly, and
 * the chunker (task 2.1) cannot recover it.
 *
 * @param documentId the {@link CorpusDocument#id()} this came from
 * @param pages      one entry per page, in order. Index 0 is page 1.
 */
public record ExtractedDocument(String documentId, java.util.List<String> pages) {

    public ExtractedDocument {
        pages = java.util.List.copyOf(pages);
    }

    public int pageCount() {
        return pages.size();
    }

    /** Total characters across all pages — the cheap sanity check that extraction produced text. */
    public int charCount() {
        return pages.stream().mapToInt(String::length).sum();
    }

    /** 1-based, matching how a reader and a citation refer to pages. */
    public String page(int pageNumber) {
        return pages.get(pageNumber - 1);
    }
}
