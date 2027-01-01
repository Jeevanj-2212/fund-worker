package com.fundadvisor.fund_worker.docs;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;

/**
 * Downloads a corpus PDF as bytes.
 *
 * <p>Separate from {@link PdfTextExtractor} on purpose. <strong>This split is the direct lesson
 * from task 1.2</strong>, where a fetch "succeeded", returned a redirect page, and parsed to zero
 * schemes with no error anywhere. When fetch and parse live in one method there is no way to ask
 * which half failed; split, the question is answered by running each against a known input.
 */
@Component
@Slf4j
public class PdfFetcher {

    /**
     * A real SID is hundreds of kilobytes. An error page, a login redirect or a "document moved"
     * stub is a few kilobytes of HTML. Below this, something is wrong regardless of status code.
     */
    private static final int MIN_PLAUSIBLE_BYTES = 20_000;

    /** {@code %PDF-} — the PDF magic number, per the file-format spec. */
    private static final byte[] PDF_MAGIC = {'%', 'P', 'D', 'F', '-'};

    private final RestClient restClient;

    public PdfFetcher(@Value("${app.data.user-agent}") String userAgent) {
        // followRedirects is NOT the default in Java's HttpClient — it is Redirect.NEVER, which
        // cost a full session in task 1.2 when AMFI answered 302 and the "successful" response
        // was the redirect notice. SEBI and AMFI both redirect; without this, every fetch here
        // would silently return nothing.
        HttpClient httpClient = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(20))
                .build();

        this.restClient = RestClient.builder()
                .requestFactory(new JdkClientHttpRequestFactory(httpClient))
                // Identify the client honestly, with a contact address. These are public
                // government and industry-body servers being used politely, not scraped.
                .defaultHeader("User-Agent", userAgent)
                .build();
    }

    /**
     * @return the PDF bytes, or empty when the response was not a usable PDF. Empty rather than
     *         an exception because one unreachable SID must not abort ingesting the other
     *         nineteen — the caller decides what a single failure means.
     */
    public Optional<byte[]> fetch(CorpusDocument document) {
        byte[] body;
        try {
            body = restClient.get()
                    .uri(document.url())
                    .retrieve()
                    .body(byte[].class);
        } catch (Exception e) {
            log.error("Fetch failed for '{}' at {}: {}", document.id(), document.url(), e.toString());
            return Optional.empty();
        }

        if (body == null || body.length < MIN_PLAUSIBLE_BYTES) {
            log.error("Fetch for '{}' returned {} bytes — too small to be a PDF. This is almost "
                            + "certainly an error page or an unfollowed redirect, not the document.",
                    document.id(), body == null ? 0 : body.length);
            return Optional.empty();
        }

        // Checked in addition to the size, because Content-Type is a claim made by the server and
        // this is a fact about the bytes. A server can send application/pdf and HTML content.
        if (!startsWithPdfMagic(body)) {
            log.error("Fetch for '{}' returned {} bytes that do not begin with %PDF- — wrong "
                    + "content type, whatever the header said.", document.id(), body.length);
            return Optional.empty();
        }

        log.info("Fetched '{}' — {} KB from {}", document.id(), body.length / 1024, document.url());
        return Optional.of(body);
    }

    private static boolean startsWithPdfMagic(byte[] body) {
        if (body.length < PDF_MAGIC.length) {
            return false;
        }
        for (int i = 0; i < PDF_MAGIC.length; i++) {
            if (body[i] != PDF_MAGIC[i]) {
                return false;
            }
        }
        return true;
    }
}
