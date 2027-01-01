package com.fundadvisor.fund_worker.docs;

import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Turns PDF bytes into text with Apache PDFBox.
 *
 * <p>Extraction is per page, driven by {@link PDFTextStripper#setStartPage}/{@code setEndPage},
 * so page numbers survive into the chunks and therefore into citations.
 *
 * <p><strong>A scanned PDF extracts to nothing and that is not an error PDFBox reports.</strong>
 * A page of scanned images yields an empty string, exactly like a page that failed for any other
 * reason. SEBI's regulations and AMFI's SIDs are generated from text, which is why this project
 * needs no OCR — but an empty extraction is checked for explicitly rather than assumed away.
 * That is the same class of bug as task 1.2's silent redirect: a success that produced nothing.
 */
@Component
@Slf4j
public class PdfTextExtractor {

    /**
     * Below this, a "successful" extraction is not believable for a regulatory document. The
     * smallest real SID probed was 37 pages and ~100,000 characters.
     */
    private static final int MIN_PLAUSIBLE_CHARS = 5_000;

    /**
     * @return the extracted text, or empty when the PDF yielded nothing usable — a scanned
     *         document, or one PDFBox could not parse.
     */
    public Optional<ExtractedDocument> extract(CorpusDocument source, byte[] pdfBytes) {
        // try-with-resources: a PDDocument holds native memory and file handles. PDFBox is
        // explicit that it must be closed, and a 106-page document leaked per ingest would
        // matter in a service that ingests on request.
        try (PDDocument pdf = Loader.loadPDF(pdfBytes)) {

            if (pdf.isEncrypted()) {
                // Some AMC-published PDFs are permission-locked. PDFBox can often still read
                // them, but saying so beats a mysterious empty result.
                log.warn("'{}' is encrypted; extraction may be partial", source.id());
            }

            int pageCount = pdf.getNumberOfPages();
            List<String> pages = new ArrayList<>(pageCount);

            PDFTextStripper stripper = new PDFTextStripper();
            // Without this, PDFBox emits text in the order the objects happen to appear in the
            // file, which for a two-column or tabular page is not reading order. Load Structure
            // tables in a SID are exactly that shape, so the setting is not cosmetic — it
            // decides whether a retrieved chunk reads as sentences or as scrambled fragments.
            stripper.setSortByPosition(true);

            for (int pageNumber = 1; pageNumber <= pageCount; pageNumber++) {
                stripper.setStartPage(pageNumber);
                stripper.setEndPage(pageNumber);
                pages.add(stripper.getText(pdf));
            }

            ExtractedDocument extracted = new ExtractedDocument(source.id(), pages);

            if (extracted.charCount() < MIN_PLAUSIBLE_CHARS) {
                log.error("'{}' extracted to only {} chars across {} pages. The PDF is most "
                                + "likely scanned images, which PDFBox reports as empty text rather "
                                + "than as a failure. OCR would be needed; this document is skipped.",
                        source.id(), extracted.charCount(), pageCount);
                return Optional.empty();
            }

            log.info("Extracted '{}' — {} pages, {} chars (~{} tokens)",
                    source.id(), pageCount, extracted.charCount(), extracted.charCount() / 4);
            return Optional.of(extracted);

        } catch (IOException e) {
            log.error("PDFBox could not parse '{}': {}", source.id(), e.toString());
            return Optional.empty();
        }
    }
}
