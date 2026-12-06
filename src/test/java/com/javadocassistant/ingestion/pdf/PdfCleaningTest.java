package com.javadocassistant.ingestion.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Règles de nettoyage unitaires : qualité de page, césures, en-têtes et pieds, numéros imprimés. */
class PdfCleaningTest {

    private final PageQualityAnalyzer analyzer = new PageQualityAnalyzer(0.10);

    @Test
    void cleanTextIsReadable() {
        var text = "Records are transparent carriers for immutable data.\n\tThey reduce boilerplate.";
        assertThat(analyzer.unreadableRatio(text)).isZero();
        assertThat(analyzer.isReadable(text)).isTrue();
    }

    @Test
    void controlReplacementAndPrivateUseCharactersMakeAPageUnreadable() {
        var garbled = "\u0001\u0002\u0003\u0004 ab � cd";
        assertThat(analyzer.unreadableRatio(garbled)).isGreaterThan(0.5);
        assertThat(analyzer.isReadable(garbled)).isFalse();
    }

    @Test
    void ratioIsComparedToTheConfiguredThreshold() {
        var text = "abcdefghi\u0001"; // 1 caractère illisible sur 10
        assertThat(new PageQualityAnalyzer(0.10).isReadable(text)).isTrue();
        assertThat(new PageQualityAnalyzer(0.05).isReadable(text)).isFalse();
        assertThatThrownBy(() -> new PageQualityAnalyzer(1.5)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void stripsResidualUnreadableCharacters() {
        assertThat(PageQualityAnalyzer.stripUnreadable("wid\u0001get�\n")).isEqualTo("widget\n");
    }

    @Test
    void joinsHyphenatedWordsOnlyBeforeALowercaseLetter() {
        assertThat(HyphenationJoiner.join("this is encap-", "sulation")).isEqualTo("this is encapsulation");
        assertThat(HyphenationJoiner.join("the Java-", "Based tool")).isEqualTo("the Java- Based tool");
        assertThat(HyphenationJoiner.join("first line", "second line")).isEqualTo("first line second line");
        assertThat(HyphenationJoiner.join("soft­hy", "phen")).isEqualTo("softhy phen");
    }

    @Test
    void recognisesStandalonePageNumbersAndRunningHeaders() {
        assertThat(HeaderFooterRemover.isPageNumber(" 42 ")).isTrue();
        assertThat(HeaderFooterRemover.isPageNumber("xiv")).isTrue();
        assertThat(HeaderFooterRemover.isPageNumber("42 widgets")).isFalse();
        assertThat(HeaderFooterRemover.carriesPageNumber("70 Chapter 4: Widgets", "70")).isTrue();
        assertThat(HeaderFooterRemover.carriesPageNumber("CHAPTER 4 WIDGETS AND GADGETS80", "80")).isTrue();
        assertThat(HeaderFooterRemover.carriesPageNumber("We counted 170 widgets", "70")).isFalse();
    }

    @Test
    void removesLinesRepeatedAtTheTopOfManyPages() {
        var pages = List.of(
                page(1, "Gadget Guide 11", "Body of page one."),
                page(2, "Gadget Guide 12", "Body of page two."),
                page(3, "Gadget Guide 13", "Body of page three."));
        var cleaned = new HeaderFooterRemover().clean(pages, Map.of());
        assertThat(cleaned).allSatisfy(page -> {
            assertThat(page.lines()).hasSize(1);
            assertThat(page.lines().getFirst().text()).startsWith("Body of page");
        });
    }

    @Test
    void detectsPrintedNumberOffsetWhenThePdfHasNoPageLabels() {
        var pages = List.of(
                page(31, "1 Chapter 1: Widgets", "Text."),
                page(32, "Widgets 2", "Text."),
                page(33, "3 Chapter 1: Widgets", "Text."));
        var labels = new PageNumberResolver().resolve(pages, null);
        assertThat(labels).containsEntry(31, "1").containsEntry(32, "2").containsEntry(33, "3");
    }

    private static PdfPage page(int number, String... lines) {
        return new PdfPage(number, java.util.Arrays.stream(lines).map(text -> new PdfLine(text, false, false)).toList());
    }
}
