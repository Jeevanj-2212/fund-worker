package com.fundadvisor.fund_worker.docs;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The declared RAG corpus, bound from {@code app.corpus} in {@code application.yml}.
 *
 * <p>Bound as a record so the list cannot be mutated after startup. The corpus is a statement of
 * what this build can cite; changing it at runtime would make a citation mean something different
 * from what was indexed.
 */
@ConfigurationProperties(prefix = "app.corpus")
public record CorpusProperties(List<CorpusDocument> documents) {

    public CorpusProperties {
        documents = documents == null ? List.of() : List.copyOf(documents);
    }

    /**
     * Every scheme code that has a curated SID — the "full coverage" tier.
     *
     * <p>Computed once at startup rather than scanned per request. With 15-20 documents the scan
     * would be cheap either way; the reason to build it once is that the answer cannot change
     * while the application runs.
     */
    public Set<Integer> coveredSchemeCodes() {
        return documents.stream()
                .filter(d -> d.type() == DocumentType.SID)
                .flatMap(d -> d.schemeCodes().stream())
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Lookup from scheme code to the SID covering it, for building citations. */
    public Map<Integer, CorpusDocument> sidBySchemeCode() {
        return documents.stream()
                .filter(d -> d.type() == DocumentType.SID)
                .flatMap(d -> d.schemeCodes().stream().map(code -> Map.entry(code, d)))
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue,
                        // A scheme listed under two SIDs is a curation mistake, not a runtime
                        // condition. Keeping the first is wrong quietly; this fails at startup.
                        (a, b) -> {
                            throw new IllegalStateException(
                                    "Scheme code is claimed by two SIDs: " + a.id() + " and " + b.id());
                        }));
    }

    public List<CorpusDocument> ofType(DocumentType type) {
        return documents.stream().filter(d -> d.type() == type).toList();
    }
}
