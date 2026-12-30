package com.fundadvisor.fund_worker.catalogue;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Keeps the scheme catalogue current.
 *
 * <p>Runs nightly after AMFI's ~11 PM IST publish, because the same file carries both the
 * catalogue and that day's NAV: one HTTP call refreshes prices for all 14,573 schemes and picks
 * up newly launched funds as a side effect. An earlier draft of the plan said weekly, which was
 * right for names and codes but would have left prices up to six days stale.
 *
 * <p><strong>This does not extend to NAV history.</strong> Fetching ~3,300 daily points for every
 * scheme nightly would be 14,573 requests for data almost nobody reads. History stays lazy — see
 * {@code MfApiClient}, fetched per fund when someone actually asks.
 *
 * <p>In a multi-replica deployment this must run on exactly one instance: three replicas would
 * mean three simultaneous downloads and three racing writers. Either pin it to a single replica
 * or guard it with a distributed lock.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CatalogueLoader {

    private final AmfiCatalogueClient amfiClient;
    private final SchemeRepository schemeRepository;

    /** 01:30 IST — comfortably after the ~11 PM publish, and off the busiest hours. */
    @Scheduled(cron = "0 30 1 * * *", zone = "Asia/Kolkata")
    public void refreshNightly() {
        log.info("Nightly catalogue refresh starting");
        int loaded = load();
        log.info("Nightly catalogue refresh finished: {} schemes", loaded);
    }

    /**
     * Downloads the catalogue and upserts it.
     *
     * <p><strong>Upsert, never delete-then-insert.</strong> Deleting first would leave a window —
     * seconds, but real — in which the table is empty and every search returns nothing. Saving
     * over the existing rows means the catalogue is never not there.
     *
     * <p>A failed download returns an empty list, and this method then does nothing at all rather
     * than writing emptiness over a perfectly good catalogue.
     *
     * @return the number of schemes written, or 0 if the fetch failed.
     */
    @Transactional
    public int load() {
        List<Scheme> schemes = amfiClient.fetchCatalogue();

        if (schemes.isEmpty()) {
            log.error("AMFI returned no schemes — leaving the existing catalogue untouched");
            return 0;
        }

        long before = schemeRepository.count();
        // saveAll on entities carrying an explicit @Id performs an upsert: Hibernate checks for
        // the row and updates it rather than inserting a duplicate.
        schemeRepository.saveAll(schemes);
        long after = schemeRepository.count();

        log.info("Catalogue loaded: {} schemes written, table went from {} to {} rows ({} new)",
                schemes.size(), before, after, after - before);
        return schemes.size();
    }
}
