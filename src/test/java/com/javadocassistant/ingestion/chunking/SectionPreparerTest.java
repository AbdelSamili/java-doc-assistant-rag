package com.javadocassistant.ingestion.chunking;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.ingestion.model.Block;
import com.javadocassistant.ingestion.model.Section;
import com.javadocassistant.ingestion.model.SourceType;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SectionPreparerTest {

    private static final List<String> IGNORED = List.of("Index", "Bibliography", "About the Author", "Table of Contents");
    private final SectionPreparer preparer = new SectionPreparer(new SectionParameters(80, IGNORED, false));

    @Test
    void shortSectionIsMergedWithTheNextSectionOfTheSameChapter() {
        var result = preparer.prepare(List.of(
                section("Chapter 1", "Intro", 30, "alpha"),
                section("Chapter 1", "Widgets", 200, "beta")));

        assertThat(result.sections()).hasSize(1);
        var merged = result.sections().getFirst();
        assertThat(merged.section()).isEqualTo("Intro ; Widgets");
        assertThat(words(merged)).isEqualTo(230);
        assertThat(merged.blocks().getFirst().text()).startsWith("alpha");
        assertThat(result.merged()).isEqualTo(1);
    }

    @Test
    void consecutiveShortSectionsAccumulateUntilTheMinimumIsReached() {
        var result = preparer.prepare(List.of(
                section("Chapter 1", "A", 30, "alpha"),
                section("Chapter 1", "B", 30, "beta"),
                section("Chapter 1", "C", 30, "gamma"),
                section("Chapter 1", "D", 120, "delta")));

        assertThat(result.sections()).extracting(Section::section).containsExactly("A ; B ; C", "D");
        assertThat(words(result.sections().getFirst())).isEqualTo(90);
    }

    @Test
    void neverMergesAcrossChaptersButJoinsThePreviousSectionAtTheEndOfAChapter() {
        var result = preparer.prepare(List.of(
                section("Chapter 1", "Widgets", 150, "alpha"),
                section("Chapter 1", "Summary", 20, "beta"),
                section("Chapter 2", "Gadgets", 150, "gamma")));

        assertThat(result.sections()).extracting(Section::chapter).containsExactly("Chapter 1", "Chapter 2");
        assertThat(result.sections().getFirst().section()).isEqualTo("Widgets ; Summary");
        assertThat(words(result.sections().getFirst())).isEqualTo(170);
    }

    @Test
    void shortSectionAloneInItsChapterIsKept() {
        var result = preparer.prepare(List.of(
                section("Chapter 1", "Lonely", 20, "alpha"),
                section("Chapter 2", "Gadgets", 150, "beta")));

        assertThat(result.sections()).extracting(Section::section).containsExactly("Lonely", "Gadgets");
        assertThat(result.merged()).isZero();
    }

    @Test
    void ignoresChaptersAndSectionsWithoutAnswerValue() {
        var result = preparer.prepare(List.of(
                section("Table of Contents (the real thing)", "", 300, "alpha"),
                section("Chapter 1", "Widgets", 150, "beta"),
                section("Chapter 1", "Bibliography", 150, "gamma"),
                section("12 Index", "A", 300, "delta"),
                section("About the Author", "About the Reviewer", 100, "epsilon")));

        assertThat(result.sections()).extracting(Section::section).containsExactly("Widgets");
        assertThat(result.ignored()).isEqualTo(4);
    }

    @Test
    void titleMatchingIgnoresCaseNumberingAndPunctuationButNotPartialWords() {
        assertThat(preparer.isIgnored("INDEX")).isTrue();
        assertThat(preparer.isIgnored("3.2 Bibliography:")).isTrue();
        assertThat(preparer.isIgnored("About the author")).isTrue();
        assertThat(preparer.isIgnored("Indexing collections")).isFalse();
        assertThat(preparer.isIgnored("Chapter 9: Unit Tests")).isFalse();
        assertThat(preparer.isIgnored("")).isFalse();
    }

    @Test
    void bibliographyParagraphCutsTheEndOfASection() {
        var blocks = new ArrayList<>(paragraphs(120, "alpha"));
        blocks.add(Block.prose("Bibliography"));
        blocks.add(Block.prose("[Fake01]: A Book About Widgets, Nobody, 2001."));
        var result = preparer.prepare(List.of(
                new Section(SourceType.BOOK, "fake.pdf", "Fake Book", "Chapter 1", "Wrapping Up", null, blocks)));

        assertThat(result.sections()).hasSize(1);
        assertThat(result.sections().getFirst().blocks()).noneMatch(block -> block.text().contains("Widgets, Nobody"));
        assertThat(words(result.sections().getFirst())).isEqualTo(120);
    }

    @Test
    void zeroMinimumDisablesMerging() {
        var noMerge = new SectionPreparer(new SectionParameters(0, List.of(), false));
        var result = noMerge.prepare(List.of(
                section("Chapter 1", "A", 5, "alpha"),
                section("Chapter 1", "B", 5, "beta")));

        assertThat(result.sections()).hasSize(2);
        assertThat(result.merged()).isZero();
    }

    @Test
    void styleGuideRulesStayInSeparateSectionsEvenWhenShort() {
        var result = preparer.prepare(List.of(
                styleGuideSection("4.1.1 Widget braces", 20, "alpha"),
                styleGuideSection("4.1.2 Widget blocks", 25, "beta"),
                styleGuideSection("4.1.3 Widget spacing", 15, "gamma")));

        assertThat(result.sections()).extracting(Section::section)
                .containsExactly("4.1.1 Widget braces", "4.1.2 Widget blocks", "4.1.3 Widget spacing");
        assertThat(result.merged()).isZero();
    }

    @Test
    void styleGuideRulesAreMergedWhenAskedLikeBooks() {
        var merging = new SectionPreparer(new SectionParameters(80, IGNORED, true));
        var result = merging.prepare(List.of(
                styleGuideSection("4.1.1 Widget braces", 20, "alpha"),
                styleGuideSection("4.1.2 Widget blocks", 25, "beta"),
                styleGuideSection("4.1.3 Widget spacing", 15, "gamma")));

        assertThat(result.sections()).extracting(Section::section)
                .containsExactly("4.1.1 Widget braces ; 4.1.2 Widget blocks ; 4.1.3 Widget spacing");
    }

    @Test
    void booksAreStillMergedWhenStyleGuideMergingIsOff() {
        var result = preparer.prepare(List.of(
                section("Chapter 1", "A", 30, "alpha"),
                section("Chapter 1", "B", 120, "beta")));

        assertThat(result.sections()).extracting(Section::section).containsExactly("A ; B");
    }

    private static Section styleGuideSection(String name, int words, String word) {
        return new Section(SourceType.STYLE_GUIDE, "guide.html", "Fake Style Guide", "4 Widgets", name,
                "https://example.org/guide.html#" + name.split(" ")[0], paragraphs(words, word));
    }

    private static Section section(String chapter, String name, int words, String word) {
        return new Section(SourceType.BOOK, "fake.pdf", "Fake Book", chapter, name, null, paragraphs(words, word));
    }

    /** Paragraphes de 10 mots au plus, faits du même mot répété. */
    private static List<Block> paragraphs(int words, String word) {
        var blocks = new ArrayList<Block>();
        for (int remaining = words; remaining > 0; remaining -= 10) {
            blocks.add(Block.prose((word + " ").repeat(Math.min(10, remaining)).strip() + "."));
        }
        return blocks;
    }

    private static int words(Section section) {
        return section.blocks().stream().mapToInt(Block::wordCount).sum();
    }
}
