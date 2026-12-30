package com.fundadvisor.fund_worker.catalogue;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Downloads and parses AMFI's official NAVAll.txt — the scheme catalogue plus the day's NAV
 * for every active scheme in India, in one 1.5 MB request.
 *
 * <p>Used instead of MFAPI's scheme list because it is the industry body's own publication, it
 * carries fund house, category and NAV that MFAPI's list does not, and it covers only
 * <strong>currently active</strong> schemes (14,573) rather than every scheme that ever existed
 * (38,089). A search box should not offer a fund that closed in 2009.
 *
 * <p><strong>The file is stateful, and that is the whole parsing problem.</strong> Fund house and
 * category are not columns — they appear as bare heading lines, and every data row below one
 * belongs to it until the next heading appears:
 *
 * <pre>
 *   Open Ended Schemes(Children's Fund - Childrens' Fund)   &lt;- category heading
 *
 *   Axis Mutual Fund                                        &lt;- fund house heading
 *
 *   135762;INF846K01WO1;-;Axis Children's Fund;Direct Plan;Growth Option;31.3614;29-Dec-2026
 *   135765;INF846K01WP8;-;Axis Children's Fund;Direct Plan;IDCW Option;28.8895;29-Dec-2026
 * </pre>
 *
 * Measured 2026-12-30: 18,457 lines, of which 14,573 are data rows, 105 category headings,
 * 1,224 fund-house headings (56 distinct) and the rest blank.
 */
@Slf4j
@Component
public class AmfiCatalogueClient {

    /** AMFI writes dates as 29-Dec-2026. Locale is pinned so the month name parses on any machine. */
    private static final DateTimeFormatter NAV_DATE =
            DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH);

    private static final int FIELD_COUNT = 8;

    private final RestClient restClient;
    private final String catalogueUrl;

    public AmfiCatalogueClient(@Value("${app.data.amfi-catalogue-url}") String catalogueUrl,
                               @Value("${app.data.user-agent}") String userAgent) {
        this.catalogueUrl = catalogueUrl;
        this.restClient = RestClient.builder()
                // AMFI refuses some default clients, so identify politely and explicitly.
                .defaultHeader("User-Agent", userAgent)
                .build();
    }

    /**
     * @return every active scheme AMFI publishes, or an empty list on failure — never null.
     *         An empty list must be treated as "the fetch failed", not "AMFI has no schemes":
     *         the caller must not wipe a good catalogue because one download went wrong.
     */
    public List<Scheme> fetchCatalogue() {
        log.info("Fetching AMFI catalogue from {}", catalogueUrl);
        String body;
        try {
            body = restClient.get().uri(catalogueUrl).retrieve().body(String.class);
        } catch (Exception e) {
            log.error("Failed to download the AMFI catalogue", e);
            return List.of();
        }
        if (body == null || body.isBlank()) {
            log.error("AMFI returned an empty body");
            return List.of();
        }
        return parse(body);
    }

    /** Visible for testing: parsing can be exercised against a fixture with no network. */
    List<Scheme> parse(String body) {
        List<Scheme> schemes = new ArrayList<>();
        Instant now = Instant.now();

        // The two pieces of state the file expects a reader to carry between lines.
        String currentCategory = null;
        String currentFundHouse = null;

        int skippedHeader = 0;
        int unparseable = 0;

        for (String rawLine : body.split("\\R")) {
            String line = rawLine.strip();
            if (line.isEmpty()) {
                continue;
            }

            // A data row is the only kind with 7 separators. Everything else is a heading.
            if (line.indexOf(';') < 0) {
                // Category headings always name a scheme class in brackets, e.g.
                // "Open Ended Schemes(Equity Scheme - Flexi Cap Fund)". Fund-house headings
                // are bare names, e.g. "Axis Mutual Fund". That bracket is the only reliable
                // way to tell them apart.
                if (line.contains("Scheme") && line.contains("(")) {
                    currentCategory = cleanCategory(line);
                } else {
                    currentFundHouse = line;
                }
                continue;
            }

            String[] f = line.split(";", -1);     // -1 keeps trailing empties, which are common
            if (f.length != FIELD_COUNT) {
                unparseable++;
                continue;
            }
            if ("Scheme Code".equals(f[0].strip())) {
                skippedHeader++;
                continue;
            }

            Scheme scheme = toScheme(f, currentFundHouse, currentCategory, now);
            if (scheme != null) {
                schemes.add(scheme);
            } else {
                unparseable++;
            }
        }

        log.info("Parsed {} schemes from AMFI ({} column headers, {} unparseable lines)",
                schemes.size(), skippedHeader, unparseable);
        return schemes;
    }

    private Scheme toScheme(String[] f, String fundHouse, String category, Instant now) {
        try {
            int schemeCode = Integer.parseInt(f[0].strip());
            String baseName = f[3].strip();
            if (baseName.isEmpty()) {
                return null;
            }

            String planRaw = f[4].strip();
            String optionRaw = f[5].strip();

            return Scheme.builder()
                    .schemeCode(schemeCode)
                    .baseName(baseName)
                    .schemeName(displayName(baseName, planRaw, optionRaw))
                    .plan(Plan.from(planRaw))
                    .optionRaw(optionRaw.isEmpty() ? null : optionRaw)
                    .optionType(OptionType.from(optionRaw))
                    .fundHouse(fundHouse)
                    .category(category)
                    // "-" is AMFI's way of writing "no ISIN", not an ISIN.
                    .isin("-".equals(f[1].strip()) || f[1].isBlank() ? null : f[1].strip())
                    .latestNav(parseNav(f[6]))
                    .latestNavDate(parseDate(f[7]))
                    .updatedAt(now)
                    .build();

        } catch (RuntimeException e) {
            log.debug("Skipping unparseable row: {}", String.join(";", f), e);
            return null;
        }
    }

    /**
     * AMFI's name field is already free of plan and option suffixes, unlike MFAPI's. Reassembling
     * them gives a display name that distinguishes the four variants a fund typically has, which
     * is what the search endpoint needs to show (task 1.2b).
     */
    private String displayName(String baseName, String plan, String option) {
        StringBuilder sb = new StringBuilder(baseName);
        if (!plan.isEmpty()) {
            sb.append(" - ").append(plan);
        }
        if (!option.isEmpty()) {
            sb.append(" - ").append(option);
        }
        return sb.toString();
    }

    /** "Open Ended Schemes(Equity Scheme - Flexi Cap Fund)" -> "Equity Scheme - Flexi Cap Fund". */
    private String cleanCategory(String heading) {
        int open = heading.indexOf('(');
        int close = heading.lastIndexOf(')');
        return (open >= 0 && close > open) ? heading.substring(open + 1, close).strip() : heading;
    }

    /** BigDecimal, never double: this is money, and the error would compound through every CAGR. */
    private BigDecimal parseNav(String raw) {
        String s = raw.strip();
        if (s.isEmpty() || "N.A.".equalsIgnoreCase(s)) {
            return null;
        }
        try {
            return new BigDecimal(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private LocalDate parseDate(String raw) {
        String s = raw.strip();
        if (s.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(s, NAV_DATE);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
