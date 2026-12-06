package com.javadocassistant.ingestion.chunking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.javadocassistant.ingestion.model.Block;
import com.javadocassistant.ingestion.model.Chunk;
import com.javadocassistant.ingestion.model.ChunkMetadata;
import com.javadocassistant.ingestion.model.PageRef;
import com.javadocassistant.ingestion.model.Section;
import com.javadocassistant.ingestion.model.SourceType;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class StructuredChunkerTest {

    private static final ChunkingParameters PARAMETERS = new ChunkingParameters(60, 100, 0.15);

    @Test
    void chunkSizesStayWithinTheConfiguredRange() {
        var chunks = new StructuredChunker(PARAMETERS).chunk(List.of(section("Widgets", paragraphs(12, 4))));

        assertThat(chunks).hasSizeGreaterThan(3);
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.metadata().wordCount()).isLessThanOrEqualTo(100));
        assertThat(chunks.subList(0, chunks.size() - 1))
                .allSatisfy(chunk -> assertThat(chunk.metadata().wordCount()).isGreaterThanOrEqualTo(60));
    }

    @Test
    void consecutiveChunksOverlapByAboutFifteenPercent() {
        var chunks = new StructuredChunker(PARAMETERS).chunk(List.of(section("Widgets", paragraphs(12, 4))));

        for (int i = 1; i < chunks.size(); i++) {
            var previous = chunks.get(i - 1).text();
            var overlap = sharedSentences(previous, chunks.get(i).text());
            int overlapWords = TextMetrics.countWords(overlap);
            int previousWords = chunks.get(i - 1).metadata().wordCount();
            assertThat(previous.replace("\n\n", " ")).endsWith(overlap);
            assertThat(overlapWords).isBetween((int) (previousWords * 0.10), (int) (previousWords * 0.30));
        }
    }

    @Test
    void noOverlapWithZeroRatio() {
        var chunks = new StructuredChunker(new ChunkingParameters(60, 100, 0.0))
                .chunk(List.of(section("Widgets", paragraphs(12, 4))));
        int total = chunks.stream().mapToInt(chunk -> chunk.metadata().wordCount()).sum();
        assertThat(total).isEqualTo(12 * 4 * 8);
    }

    @Test
    void neverOverlapsAcrossSections() {
        var chunks = new StructuredChunker(PARAMETERS).chunk(List.of(
                section("First", paragraphs(6, 4, "alpha")),
                section("Second", paragraphs(6, 4, "beta"))));

        assertThat(chunks.stream().filter(chunk -> chunk.metadata().section().equals("Second")))
                .allSatisfy(chunk -> assertThat(chunk.text()).doesNotContain("alpha"));
        assertThat(chunks.stream().filter(chunk -> chunk.metadata().section().equals("First")))
                .allSatisfy(chunk -> assertThat(chunk.text()).doesNotContain("beta"));
    }

    @Test
    void codeBlockUnderTheCodeLimitIsNeverSplit() {
        var largeCode = Block.code(IntStream.range(0, 22)
                .mapToObj(i -> "int widget" + i + " = compute(" + i + ");")
                .collect(Collectors.joining("\n"))); // 88 mots : sous le seuil, mais remplit presque un chunk
        var smallCode = Block.code("Widget widget = new Widget();\nwidget.start();");
        var blocks = new ArrayList<>(paragraphs(3, 4));
        blocks.add(smallCode);
        blocks.addAll(paragraphs(3, 4, "gamma"));
        blocks.add(largeCode);
        blocks.addAll(paragraphs(3, 4, "delta"));

        var chunks = new StructuredChunker(PARAMETERS).chunk(List.of(section("Code", blocks)));

        for (Block code : List.of(smallCode, largeCode)) {
            var containing = chunks.stream().filter(chunk -> chunk.text().contains(code.text())).toList();
            assertThat(containing).isNotEmpty();
            assertThat(containing).allSatisfy(chunk -> assertThat(chunk.metadata().hasCode()).isTrue());
            var firstLine = code.text().lines().findFirst().orElseThrow();
            assertThat(chunks.stream().filter(chunk -> chunk.text().contains(firstLine)))
                    .allSatisfy(chunk -> assertThat(chunk.text()).contains(code.text()));
        }
    }

    @Test
    void longCodeBlockIsSplitAtBlankLinesBetweenMethods() {
        var methods = IntStream.range(0, 3).mapToObj(StructuredChunkerTest::fakeMethod).toList(); // 3 x 100 mots
        var code = Block.code(String.join("\n\n", methods));
        assertThat(code.wordCount()).isEqualTo(300);
        var parameters = new ChunkingParameters(150, 250, 0.0, 250);

        var chunks = new StructuredChunker(parameters).chunk(List.of(section("Listing", List.of(code))));

        assertThat(chunks).hasSize(2);
        assertThat(chunks).allSatisfy(chunk -> {
            assertThat(chunk.metadata().wordCount()).isLessThanOrEqualTo(250);
            assertThat(chunk.metadata().hasCode()).isTrue();
            assertThat(chunk.text()).startsWith("```\n").endsWith("\n```");
        });
        for (String method : methods) {
            assertThat(chunks).as("une méthode n'est jamais coupée")
                    .anySatisfy(chunk -> assertThat(chunk.text()).contains(method));
        }
        var rejoined = chunks.stream().map(chunk -> chunk.text().replace("```\n", "").replace("\n```", ""))
                .collect(Collectors.joining("\n\n"));
        assertThat(rejoined).isEqualTo(code.text());
    }

    @Test
    void codeWithoutBlankLinesIsSplitAtLineBreaks() {
        var lines = IntStream.range(0, 80).mapToObj(i -> "widget.add(" + i + ", gadget" + i + ", true, false);").toList();
        var code = Block.code(String.join("\n", lines)); // 80 lignes de 4 mots = 320 mots

        var pieces = new CodeBlockSplitter(250).split(code);

        assertThat(pieces).hasSize(2);
        assertThat(pieces).allSatisfy(piece -> {
            assertThat(piece.code()).isTrue();
            assertThat(piece.wordCount()).isLessThanOrEqualTo(250);
        });
        assertThat(pieces.stream().map(Block::text).collect(Collectors.joining("\n"))).isEqualTo(code.text());
    }

    @Test
    void codeLimitNeverExceedsTheChunkMaximum() {
        var code = Block.code(String.join("\n\n", fakeMethod(0), fakeMethod(1))); // 200 mots
        var pages = new Block(code.text(), true, new PageRef(30, "12"), new PageRef(31, "13"));

        var pieces = new CodeBlockSplitter(new ChunkingParameters(60, 150, 0.15, 250).effectiveMaxCodeWords())
                .split(pages);

        assertThat(pieces).hasSize(2);
        assertThat(pieces).allSatisfy(piece -> {
            assertThat(piece.wordCount()).isLessThanOrEqualTo(150);
            assertThat(piece.start().label()).isEqualTo("12");
            assertThat(piece.end().label()).isEqualTo("13");
        });
    }

    @Test
    void sizeAndOverlapAreConfigurable() {
        var blocks = paragraphs(20, 4);
        int smallChunks = new StructuredChunker(new ChunkingParameters(30, 50, 0.15)).chunk(List.of(section("W", blocks))).size();
        int largeChunks = new StructuredChunker(new ChunkingParameters(150, 250, 0.15)).chunk(List.of(section("W", blocks))).size();
        assertThat(smallChunks).isGreaterThan(largeChunks);
        assertThatThrownBy(() -> new ChunkingParameters(500, 300, 0.15)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ChunkingParameters(300, 500, 0.9)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void bookChunkMetadataIsComplete() {
        var blocks = List.of(
                new Block(sentences(10, "page-seven"), false, new PageRef(17, "7"), new PageRef(17, "7")),
                new Block(sentences(10, "page-eight"), false, new PageRef(18, "8"), new PageRef(18, "8")));
        var bookSection = new Section(SourceType.BOOK, "widgets.pdf", "The Widget Book", "Chapter 1", "Gadgets", null, blocks);

        ChunkMetadata metadata = new StructuredChunker(new ChunkingParameters(150, 300, 0.15))
                .chunk(List.of(bookSection)).getFirst().metadata();

        assertThat(metadata.toMap()).containsEntry(ChunkMetadata.SOURCE_TYPE, "book")
                .containsEntry(ChunkMetadata.SOURCE_ID, "widgets.pdf")
                .containsEntry(ChunkMetadata.TITLE, "The Widget Book")
                .containsEntry(ChunkMetadata.CHAPTER, "Chapter 1")
                .containsEntry(ChunkMetadata.SECTION, "Gadgets")
                .containsEntry(ChunkMetadata.PAGE_START, "7")
                .containsEntry(ChunkMetadata.PAGE_END, "8")
                .containsEntry(ChunkMetadata.PDF_PAGE_START, 17)
                .containsEntry(ChunkMetadata.PDF_PAGE_END, 18)
                .containsEntry(ChunkMetadata.HAS_CODE, "false")
                .containsEntry(ChunkMetadata.CHUNK_INDEX, 0)
                .doesNotContainKey(ChunkMetadata.URL);
        assertThat(metadata.wordCount()).isEqualTo(160);
    }

    @Test
    void documentationChunkMetadataHasUrlAndNoPages() {
        var docSection = new Section(SourceType.OFFICIAL_DOC, "dev.java/widgets.md", "Building Widgets", "Basics",
                "Creating a Widget", "https://dev.java/learn/widgets/#creating",
                List.of(Block.prose(sentences(3, "doc")), Block.code("Widget.create();")));

        Chunk chunk = new StructuredChunker(PARAMETERS).chunk(List.of(docSection)).getFirst();

        assertThat(chunk.metadata().toMap()).containsEntry(ChunkMetadata.SOURCE_TYPE, "official-doc")
                .containsEntry(ChunkMetadata.URL, "https://dev.java/learn/widgets/#creating")
                .containsEntry(ChunkMetadata.HAS_CODE, "true")
                .doesNotContainKeys(ChunkMetadata.PAGE_START, ChunkMetadata.PDF_PAGE_START);
        assertThat(chunk.text()).contains("```\nWidget.create();\n```");
        assertThat(chunk.textForEmbedding()).startsWith("Building Widgets › Basics › Creating a Widget\n\n");
        assertThat(chunk.metadata().toLangChainMetadata().getString(ChunkMetadata.URL))
                .isEqualTo("https://dev.java/learn/widgets/#creating");
    }

    // --- données factices ---

    private static Section section(String name, List<Block> blocks) {
        return new Section(SourceType.BOOK, "fake.pdf", "Fake Book", "Chapter", name, null, blocks);
    }

    /** Méthode factice de 100 mots : signature (3 mots), 24 lignes de 4 mots, accolade fermante. */
    private static String fakeMethod(int number) {
        var body = IntStream.range(0, 24)
                .mapToObj(i -> "    gadget.tune(" + number + ", " + i + ", widget, true);")
                .collect(Collectors.joining("\n"));
        return "void tuneWidget" + number + "() {\n" + body + "\n}";
    }

    /** {@code count} paragraphes de {@code sentencesPerParagraph} phrases de 8 mots. */
    private static List<Block> paragraphs(int count, int sentencesPerParagraph) {
        return paragraphs(count, sentencesPerParagraph, "widget");
    }

    private static List<Block> paragraphs(int count, int sentencesPerParagraph, String tag) {
        return IntStream.range(0, count)
                .mapToObj(p -> Block.prose(sentences(sentencesPerParagraph, tag + p)))
                .toList();
    }

    private static String sentences(int count, String tag) {
        return IntStream.range(0, count)
                .mapToObj(s -> "Sentence " + s + " about " + tag + " explains one small idea.")
                .collect(Collectors.joining(" "));
    }

    /** Plus longue suite de phrases qui termine {@code previous} et commence {@code next}. */
    private static String sharedSentences(String previous, String next) {
        var sentences = TextMetrics.sentences(previous.replace("\n\n", " "));
        for (int start = 0; start < sentences.size(); start++) {
            var tail = String.join(" ", sentences.subList(start, sentences.size()));
            if (next.replace("\n\n", " ").startsWith(tail)) {
                return tail;
            }
        }
        return "";
    }
}
