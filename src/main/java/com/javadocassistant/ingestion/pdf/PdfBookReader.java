package com.javadocassistant.ingestion.pdf;

import com.javadocassistant.ingestion.model.Block;
import com.javadocassistant.ingestion.model.PageRef;
import com.javadocassistant.ingestion.model.Section;
import com.javadocassistant.ingestion.model.SourceDocument;
import com.javadocassistant.ingestion.model.SourceType;
import com.javadocassistant.ingestion.pdf.OutlineResolver.OutlineEntry;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

/**
 * Lit un livre PDF et le transforme en sections (chapitre et section issus des signets),
 * après nettoyage : pages illisibles écartées, en-têtes et pieds supprimés, césures recollées.
 */
public final class PdfBookReader {

    private final PageQualityAnalyzer qualityAnalyzer;
    private final Map<String, String> bookTitles;
    private final HeaderFooterRemover headerFooterRemover = new HeaderFooterRemover();
    private final PageNumberResolver pageNumberResolver = new PageNumberResolver();
    private final OutlineResolver outlineResolver = new OutlineResolver();
    private final PdfBlockAssembler blockAssembler = new PdfBlockAssembler();

    /**
     * @param bookTitles titre lisible indexé par nom de fichier sans extension
     */
    public PdfBookReader(PageQualityAnalyzer qualityAnalyzer, Map<String, String> bookTitles) {
        this.qualityAnalyzer = qualityAnalyzer;
        this.bookTitles = Map.copyOf(bookTitles);
    }

    public SourceDocument read(Path file) throws IOException {
        var fileName = file.getFileName().toString();
        try (PDDocument document = Loader.loadPDF(file.toFile())) {
            var allPages = new LayoutAwareTextStripper().extract(document);
            var readablePages = new ArrayList<PdfPage>();
            for (PdfPage page : allPages) {
                if (qualityAnalyzer.isReadable(page.text())) {
                    readablePages.add(withoutUnreadableCharacters(page));
                }
            }
            var labels = pageNumberResolver.resolve(readablePages, document.getDocumentCatalog().getPageLabels());
            var cleanPages = headerFooterRemover.clean(readablePages, labels);
            var outline = outlineResolver.entries(document);
            var title = resolveTitle(fileName, document);
            var sections = buildSections(fileName, title, cleanPages, labels, outline);
            return new SourceDocument(fileName, SourceType.BOOK, sections,
                    allPages.size(), allPages.size() - readablePages.size());
        }
    }

    private String resolveTitle(String fileName, PDDocument document) {
        var stem = fileName.replaceFirst("\\.[^.]+$", "");
        var configured = bookTitles.get(stem);
        if (configured != null && !configured.isBlank()) {
            return configured;
        }
        var infoTitle = document.getDocumentInformation().getTitle();
        return infoTitle == null || infoTitle.isBlank() ? stem : infoTitle.strip();
    }

    private static PdfPage withoutUnreadableCharacters(PdfPage page) {
        var lines = page.lines().stream()
                .map(line -> line.withText(PageQualityAnalyzer.stripUnreadable(line.text())))
                .filter(line -> !line.text().isBlank())
                .toList();
        return page.withLines(lines);
    }

    private List<Section> buildSections(String fileName, String title, List<PdfPage> pages,
            Map<Integer, String> labels, List<OutlineEntry> outline) {
        var builder = new SectionsBuilder(fileName, title);
        var position = new OutlinePosition();
        int nextEntry = 0;

        for (PdfPage page : pages) {
            while (nextEntry < outline.size() && outline.get(nextEntry).pdfPage() < page.pdfPage()) {
                position.enter(outline.get(nextEntry++));
            }
            var pageRef = new PageRef(page.pdfPage(), labels.getOrDefault(page.pdfPage(), Integer.toString(page.pdfPage())));
            var lines = page.lines();
            int segmentStart = 0;
            while (nextEntry < outline.size() && outline.get(nextEntry).pdfPage() == page.pdfPage()) {
                var entry = outline.get(nextEntry++);
                int headingLine = findHeading(lines, entry.title(), segmentStart);
                builder.add(position, blockAssembler.assemble(lines.subList(segmentStart, headingLine), pageRef));
                segmentStart = headingLine;
                position.enter(entry);
            }
            builder.add(position, blockAssembler.assemble(lines.subList(segmentStart, lines.size()), pageRef));
        }
        return builder.build();
    }

    /** Ligne où commence le titre du signet ; à défaut, début du segment courant. */
    private static int findHeading(List<PdfLine> lines, String title, int from) {
        for (int i = from; i < lines.size(); i++) {
            if (OutlineResolver.lineMatchesTitle(lines.get(i).text(), title)) {
                return i;
            }
        }
        return from;
    }

    /** Chapitre (signet de niveau 0) et section (signet le plus profond) courants. */
    private static final class OutlinePosition {

        private final List<String> titlesByLevel = new ArrayList<>();

        void enter(OutlineEntry entry) {
            while (titlesByLevel.size() > entry.level()) {
                titlesByLevel.removeLast();
            }
            while (titlesByLevel.size() < entry.level()) {
                titlesByLevel.add("");
            }
            titlesByLevel.add(entry.title());
        }

        String chapter() {
            return titlesByLevel.isEmpty() ? "" : titlesByLevel.getFirst();
        }

        String section() {
            return titlesByLevel.size() < 2 ? "" : titlesByLevel.getLast();
        }
    }

    /** Accumule les blocs dans des sections, en fusionnant les blocs coupés par un saut de page. */
    private static final class SectionsBuilder {

        private final String fileName;
        private final String title;
        private final List<Section> sections = new ArrayList<>();
        private String chapter;
        private String section;
        private List<Block> blocks = new ArrayList<>();

        SectionsBuilder(String fileName, String title) {
            this.fileName = fileName;
            this.title = title;
        }

        void add(OutlinePosition position, List<Block> newBlocks) {
            if (newBlocks.isEmpty()) {
                return;
            }
            if (!position.chapter().equals(chapter) || !position.section().equals(section)) {
                close();
                chapter = position.chapter();
                section = position.section();
            }
            for (Block block : newBlocks) {
                if (!blocks.isEmpty()) {
                    var merged = PdfBlockAssembler.mergeIfContinued(blocks.getLast(), block);
                    if (merged != null && blocks.getLast().end().pdfPage() != block.start().pdfPage()) {
                        blocks.set(blocks.size() - 1, merged);
                        continue;
                    }
                }
                blocks.add(block);
            }
        }

        List<Section> build() {
            close();
            return List.copyOf(sections);
        }

        private void close() {
            if (!blocks.isEmpty()) {
                sections.add(new Section(SourceType.BOOK, fileName, title, chapter, section, null, blocks));
            }
            blocks = new ArrayList<>();
        }
    }
}
