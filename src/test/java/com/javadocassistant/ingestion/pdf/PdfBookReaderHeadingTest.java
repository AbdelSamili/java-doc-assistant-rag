package com.javadocassistant.ingestion.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import com.javadocassistant.ingestion.model.Section;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Titre de signet qui ne correspond pas exactement au texte de la page. */
class PdfBookReaderHeadingTest {

    @TempDir
    Path tempDir;

    private java.util.List<Section> read(String sectionBookmark) throws IOException {
        var pdf = FakeBookPdf.create(tempDir.resolve("fake-book.pdf"), sectionBookmark);
        return new PdfBookReader(new PageQualityAnalyzer(0.10), Map.of()).read(pdf).sections();
    }

    @Test
    void bookmarkWithATypoStillSplitsAtTheHeading() throws IOException {
        var sections = read("Section 1.1 Gadgetz");

        assertThat(sections).extracting(Section::chapter, Section::section).containsExactly(
                tuple(FakeBookPdf.CHAPTER_1, ""),
                tuple(FakeBookPdf.CHAPTER_1, "Section 1.1 Gadgetz"),
                tuple(FakeBookPdf.CHAPTER_2, ""));
        assertThat(sections.get(0).blocks().getLast().text()).contains("small parts are easier to replace");
    }

    @Test
    void headingMissingFromThePageGivesBothTitlesToThatPageOnly() throws IOException {
        var sections = read("Gizmo Corner");

        // Page 2 : on ne sait pas où finit l'introduction du chapitre, elle porte les deux titres ;
        // page 3 : la nouvelle section seule.
        assertThat(sections).extracting(Section::chapter, Section::section).containsExactly(
                tuple(FakeBookPdf.CHAPTER_1, ""),
                tuple(FakeBookPdf.CHAPTER_1, FakeBookPdf.CHAPTER_1 + " / Gizmo Corner"),
                tuple(FakeBookPdf.CHAPTER_1, "Gizmo Corner"),
                tuple(FakeBookPdf.CHAPTER_2, ""));
        assertThat(sections.get(1).blocks().getFirst().text()).contains("small parts are easier to replace");
        assertThat(sections.get(2).blocks().getFirst().text()).startsWith("Gadgets can be grouped");
    }
}
