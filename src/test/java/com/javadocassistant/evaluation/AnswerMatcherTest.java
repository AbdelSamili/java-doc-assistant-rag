package com.javadocassistant.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.retrieval.SourceReference;
import org.junit.jupiter.api.Test;

/** Règle de correspondance sur des références factices. */
class AnswerMatcherTest {

    private final AnswerMatcher matcher = new AnswerMatcher();

    @Test
    void sectionMatchesItsOwnNumberButNotALongerOne() {
        var item1 = new ExpectedAnswer("widgets.pdf", "2 Widgets", "Item 1", "5-9");

        assertThat(matcher.matches(item1, book("2 Widgets", "Item 1: Build widgets", "5", "6"))).isTrue();
        assertThat(matcher.matches(item1, book("2 Widgets", "Item 10: Paint widgets", "40", "42"))).isFalse();
    }

    @Test
    void mergedSectionsAreComparedOneByOne() {
        var expected = new ExpectedAnswer("widgets.pdf", null, "Method Names", null);
        assertThat(matcher.matches(expected, book("Ch 2", "Class Names ; Method Names", "25", "25"))).isTrue();
        assertThat(matcher.matches(expected, book("Ch 2", "Class Names", "25", "25"))).isFalse();
    }

    @Test
    void bookPassageInANeighbourSectionMatchesWhenChapterAndPagesOverlap() {
        var expected = new ExpectedAnswer("widgets.pdf", "Chapter 3", "The do-while Loop", "83-85");
        assertThat(matcher.matches(expected, book("Chapter 3: Loops", "The while Loop", "82", "84"))).isTrue();
        assertThat(matcher.matches(expected, book("Chapter 3: Loops", "Nested Loops", "99", "100"))).isFalse();
        assertThat(matcher.matches(expected, book("Chapter 4: Classes", "Methods", "83", "84"))).isFalse();
    }

    @Test
    void chapterLevelAnswerUsesChapterAndPageRange() {
        var expected = new ExpectedAnswer("widgets.pdf", "Chapter 12: Gadgets", null, "424-431");
        assertThat(matcher.matches(expected, book("Chapter 12: Gadgets and More", "Boxing", "426", "427"))).isTrue();
        assertThat(matcher.matches(expected, book("Chapter 12: Gadgets and More", "Enumerations", "410", "411"))).isFalse();
        assertThat(matcher.matches(new ExpectedAnswer("widgets.pdf", "Chapter 12", null, null),
                book("Chapter 12: Gadgets", "Anything", "xii", "xii"))).isTrue();
    }

    @Test
    void numberedStyleGuideSectionsMatchTheirSubsections() {
        var expected = new ExpectedAnswer("guide.html", null, "4.8.4", null);
        assertThat(matcher.matches(expected, guide("4.8.4.1 Indentation"))).isTrue();
        assertThat(matcher.matches(expected, guide("4.8.3.2 No C-style arrays ; 4.8.4 Switch statements"))).isTrue();
        assertThat(matcher.matches(expected, guide("4.8.40 Imaginary"))).isFalse();
    }

    @Test
    void documentationIsMatchedByUrlPrefixAndOptionalSection() {
        var page = new ExpectedAnswer("https://dev.java/learn/gadgets/", null, null, null);
        var section = new ExpectedAnswer("https://dev.java/learn/gadgets/", null, "Creating Gadgets", null);
        var found = doc("https://dev.java/learn/gadgets/#creating", "Creating gadgets");

        assertThat(matcher.matches(page, found)).isTrue();
        assertThat(matcher.matches(section, found)).isTrue();
        assertThat(matcher.matches(page, doc("https://dev.java/learn/widgets/#intro", "Intro"))).isFalse();
        assertThat(matcher.matches(new ExpectedAnswer("widgets.pdf", null, null, null), found)).isFalse();
    }

    @Test
    void typographicApostrophesAreIgnored() {
        var expected = new ExpectedAnswer("widgets.pdf", null, "Don't Return Null", null);
        assertThat(matcher.matches(expected, book("Ch 7", "Don’t Return Null", "110", "111"))).isTrue();
    }

    private static SourceReference book(String chapter, String section, String from, String to) {
        return new SourceReference("book", "widgets.pdf", "The Widget Book", chapter, section, from, to, null);
    }

    private static SourceReference guide(String section) {
        return new SourceReference("style-guide", "guide.html", "Guide", "4 Formatting", section, null, null,
                "https://example.org/guide#s4");
    }

    private static SourceReference doc(String url, String section) {
        return new SourceReference("official-doc", "dev.java/gadgets.md", "Gadgets", "Basics", section, null, null, url);
    }
}
