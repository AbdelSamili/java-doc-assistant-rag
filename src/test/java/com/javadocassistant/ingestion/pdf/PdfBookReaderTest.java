package com.javadocassistant.ingestion.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.ingestion.model.Block;
import com.javadocassistant.ingestion.model.Section;
import com.javadocassistant.ingestion.model.SourceDocument;
import com.javadocassistant.ingestion.model.SourceType;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PdfBookReaderTest {

    @TempDir
    static Path tempDir;

    private static SourceDocument book;

    @BeforeAll
    static void readFakeBook() throws IOException {
        var pdf = FakeBookPdf.create(tempDir.resolve("fake-book.pdf"));
        var reader = new PdfBookReader(new PageQualityAnalyzer(0.10), Map.of("fake-book", "The Fake Widget Book"));
        book = reader.read(pdf);
    }

    @Test
    void countsReadAndDiscardedPages() {
        assertThat(book.sourceType()).isEqualTo(SourceType.BOOK);
        assertThat(book.sourceId()).isEqualTo("fake-book.pdf");
        assertThat(book.unitsRead()).isEqualTo(5);
        assertThat(book.unitsDiscarded()).isEqualTo(1);
    }

    @Test
    void unreadablePageIsNotIndexed() {
        assertThat(allBlocks()).noneMatch(block -> block.start().pdfPage() == 5);
        assertThat(allText()).doesNotContain("");
    }

    @Test
    void removesRepeatedHeadersAndPageNumbers() {
        assertThat(allText()).doesNotContain(FakeBookPdf.HEADER);
        assertThat(allBlocks()).noneMatch(block -> block.text().strip().matches("\\d+"));
    }

    @Test
    void joinsWordsSplitByHyphenation() {
        assertThat(allText()).contains("encapsulation").doesNotContain("encap-");
    }

    @Test
    void usesPrintedPageNumbers() {
        var firstBlock = book.sections().getFirst().blocks().getFirst();
        assertThat(firstBlock.start().pdfPage()).isEqualTo(1);
        assertThat(firstBlock.start().label()).isEqualTo(Integer.toString(1 + FakeBookPdf.PAGE_OFFSET));
    }

    @Test
    void takesChapterAndSectionFromBookmarks() {
        assertThat(book.sections()).extracting(Section::chapter, Section::section).containsExactly(
                org.assertj.core.groups.Tuple.tuple(FakeBookPdf.CHAPTER_1, ""),
                org.assertj.core.groups.Tuple.tuple(FakeBookPdf.CHAPTER_1, FakeBookPdf.SECTION_1_1),
                org.assertj.core.groups.Tuple.tuple(FakeBookPdf.CHAPTER_2, ""));
        assertThat(book.sections()).allSatisfy(section -> {
            assertThat(section.title()).isEqualTo("The Fake Widget Book");
            assertThat(section.url()).isNull();
        });
    }

    @Test
    void splitsSectionAtTheHeadingLineInsideThePage() {
        var chapterIntro = book.sections().get(0);
        assertThat(chapterIntro.blocks().getLast().text()).contains("small parts are easier to replace");
        var gadgets = book.sections().get(1);
        assertThat(gadgets.blocks().getFirst().text()).startsWith(FakeBookPdf.SECTION_1_1);
    }

    @Test
    void detectsCodeWrittenInMonospaceFont() {
        var codeBlocks = allBlocks().stream().filter(Block::code).toList();
        assertThat(codeBlocks).hasSize(1);
        var code = codeBlocks.getFirst().text();
        FakeBookPdf.CODE_LINES.forEach(line -> assertThat(code).contains(line.strip()));
        assertThat(allBlocks().stream().filter(block -> !block.code()))
                .noneMatch(block -> block.text().contains("private final String label"));
    }

    private static List<Block> allBlocks() {
        return book.sections().stream().flatMap(section -> section.blocks().stream()).toList();
    }

    private static String allText() {
        return String.join("\n", allBlocks().stream().map(Block::text).toList());
    }
}
