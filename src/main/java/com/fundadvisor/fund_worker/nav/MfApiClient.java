package com.fundadvisor.fund_worker.nav;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

@Slf4j
@Component
public class MfApiClient {

    private final RestClient restClient;

    public MfApiClient(@Value("${app.data.mfapi-base-url}") String baseUrl,
                       @Value("${app.data.user-agent}") String userAgent) {

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("User-Agent", userAgent)
                .build();
    }


    public Optional<SchemeNavResponse> fetch(int schemeCode) {
        try {
            SchemeNavResponse response = restClient.get()
                    .uri("/mf/{schemeCode}", schemeCode)
                    .retrieve()
                    .body(SchemeNavResponse.class);

            // MFAPI answers an unknown scheme code with HTTP 200 and status "FAIL" rather than a
            // 404, so the status field has to be checked explicitly - the HTTP code alone lies.
            if (response == null || !"SUCCESS".equals(response.status())) {
                log.warn("MFAPI returned no usable data for scheme {} (status={})",
                        schemeCode, response == null ? "null body" : response.status());
                return Optional.empty();
            }

            if (response.data() == null || response.data().isEmpty()) {
                log.warn("MFAPI returned an empty NAV series for scheme {}", schemeCode);
                return Optional.empty();
            }

            log.info("Fetched {} NAV points for scheme {} ({})",
                    response.data().size(), schemeCode, response.meta().schemeName());
            return Optional.of(response);

        } catch (Exception e) {
            log.error("Failed to fetch NAV for scheme {}", schemeCode, e);
            return Optional.empty();
        }
    }



    public Map<Integer, SchemeNavResponse> fetchAll(List<Integer> schemeCodes) {
        if (schemeCodes == null || schemeCodes.isEmpty()) {
            return Map.of();
        }

        Map<Integer, SchemeNavResponse> results = new HashMap<>();

        // try-with-resources: close() waits for every task to finish, so there is no need to
        // track completion by hand.
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {

            Map<Integer, Future<Optional<SchemeNavResponse>>> futures = new HashMap<>();
            for (Integer code : schemeCodes.stream().distinct().toList()) {
                futures.put(code, executor.submit(() -> fetch(code)));
            }

            for (Map.Entry<Integer, Future<Optional<SchemeNavResponse>>> entry : futures.entrySet()) {
                try {
                    entry.getValue().get().ifPresent(response -> results.put(entry.getKey(), response));
                } catch (ExecutionException e) {
                    log.error("Fetch task failed for scheme {}", entry.getKey(), e.getCause());
                } catch (InterruptedException e) {
                    // Restore the flag rather than swallowing it: something above us is trying to
                    // shut down, and the rest of the stack needs to be able to see that.
                    Thread.currentThread().interrupt();
                    log.warn("Interrupted while fetching scheme {}", entry.getKey());
                    break;
                }
            }
        }

        log.info("Fetched {} of {} requested schemes", results.size(), schemeCodes.size());
        return results;
    }
}
