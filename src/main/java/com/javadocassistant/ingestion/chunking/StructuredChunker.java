package com.javadocassistant.ingestion.chunking;

import com.javadocassistant.ingestion.model.Block;
import com.javadocassistant.ingestion.model.Chunk;
import com.javadocassistant.ingestion.model.ChunkMetadata;
import com.javadocassistant.ingestion.model.PageRef;
import com.javadocassistant.ingestion.model.Section;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Découpe chaque section en chunks de {@code minWords} à {@code maxWords} mots.
 *
 * <ul>
 *   <li>le découpage ne franchit jamais une frontière de section ;</li>
 *   <li>un paragraphe trop long est coupé entre deux phrases ;</li>
 *   <li>un bloc de code plus long que {@link ChunkingParameters#effectiveMaxCodeWords()} est coupé aux
 *       lignes vides ({@link CodeBlockSplitter}) ; sinon il n'est jamais coupé ;</li>
 *   <li>chaque chunk reprend la fin du précédent (même section) : phrases entières,
 *       ou bloc de code entier s'il est court.</li>
 * </ul>
 */
public final class StructuredChunker {

    /** Un chunk final dont la partie nouvelle est plus petite que cette part de min est fusionné au précédent. */
    private static final double TAIL_MERGE_RATIO = 0.25;
    private static final String FENCE = "```";

    private final ChunkingParameters parameters;
    private final CodeBlockSplitter codeSplitter;

    public StructuredChunker(ChunkingParameters parameters) {
        this.parameters = Objects.requireNonNull(parameters, "parameters");
        this.codeSplitter = new CodeBlockSplitter(parameters.effectiveMaxCodeWords());
    }

    /** Découpe les sections d'une source ; l'index des chunks est continu sur toute la source. */
    public List<Chunk> chunk(List<Section> sections) {
        var chunks = new ArrayList<Chunk>();
        for (Section section : sections) {
            for (List<Piece> pieces : packSection(section)) {
                chunks.add(toChunk(section, pieces, chunks.size()));
            }
        }
        return chunks;
    }

    private List<List<Piece>> packSection(Section section) {
        var packed = new ArrayList<List<Piece>>();
        var current = new ArrayList<Piece>();
        int newWords = 0;

        for (Block block : expand(section.blocks())) {
            var piece = new Piece(block, false);
            if (words(current) + piece.words() > parameters.maxWords() && newWords > 0) {
                if (!block.code() && newWords < parameters.minWords()) {
                    var split = splitToFit(block, parameters.maxWords() - words(current));
                    if (split != null) {
                        current.add(new Piece(split.head(), false));
                        piece = new Piece(split.tail(), false);
                    }
                }
                packed.add(current);
                current = new ArrayList<>(overlapFrom(current));
                newWords = 0;
                if (words(current) + piece.words() > parameters.maxWords()) {
                    current.clear();
                }
            }
            current.add(piece);
            newWords += piece.words();
        }

        if (newWords > 0) {
            mergeOrAppendTail(packed, current, newWords);
        }
        return packed;
    }

    /** Évite un dernier chunk fait presque uniquement de chevauchement. */
    private void mergeOrAppendTail(List<List<Piece>> packed, List<Piece> tail, int newWords) {
        if (!packed.isEmpty() && newWords < parameters.minWords() * TAIL_MERGE_RATIO) {
            var previous = packed.getLast();
            var fresh = tail.stream().filter(piece -> !piece.overlap()).toList();
            if (words(previous) + words(fresh) <= parameters.maxWords()) {
                previous.addAll(fresh);
                return;
            }
        }
        packed.add(tail);
    }

    /** Coupe les paragraphes plus longs que maxWords entre deux phrases, et les blocs de code trop longs. */
    private List<Block> expand(List<Block> blocks) {
        var result = new ArrayList<Block>();
        for (Block block : blocks) {
            if (block.code()) {
                if (block.wordCount() > 0) {
                    result.addAll(codeSplitter.split(block));
                }
                continue;
            }
            if (block.wordCount() <= parameters.maxWords()) {
                if (block.wordCount() > 0) {
                    result.add(block);
                }
                continue;
            }
            var group = new StringBuilder();
            for (String sentence : sentencesWithinLimit(block.text())) {
                if (TextMetrics.countWords(group + " " + sentence) > parameters.maxWords() && !group.isEmpty()) {
                    result.add(block.withText(group.toString()));
                    group.setLength(0);
                }
                group.append(group.isEmpty() ? "" : " ").append(sentence);
            }
            if (!group.isEmpty()) {
                result.add(block.withText(group.toString()));
            }
        }
        return result;
    }

    private List<String> sentencesWithinLimit(String text) {
        var result = new ArrayList<String>();
        for (String sentence : TextMetrics.sentences(text)) {
            if (TextMetrics.countWords(sentence) > parameters.maxWords()) {
                result.addAll(TextMetrics.splitByWords(sentence, parameters.maxWords()));
            } else {
                result.add(sentence);
            }
        }
        return result;
    }

    /** Premières phrases du paragraphe qui tiennent dans {@code budget} mots, et le reste. */
    private static Split splitToFit(Block block, int budget) {
        var sentences = TextMetrics.sentences(block.text());
        var head = new StringBuilder();
        int index = 0;
        while (index < sentences.size()
                && TextMetrics.countWords(head + " " + sentences.get(index)) <= budget) {
            head.append(head.isEmpty() ? "" : " ").append(sentences.get(index));
            index++;
        }
        if (index == 0 || index == sentences.size()) {
            return null;
        }
        var tail = String.join(" ", sentences.subList(index, sentences.size()));
        return new Split(block.withText(head.toString()), block.withText(tail));
    }

    /** Fin du chunk émis reprise au début du suivant : environ overlapRatio de sa taille. */
    private List<Piece> overlapFrom(List<Piece> emitted) {
        int target = (int) Math.round(words(emitted) * parameters.overlapRatio());
        var overlap = new ArrayList<Piece>();
        int collected = 0;
        for (int i = emitted.size() - 1; i >= 0 && collected < target; i--) {
            Block block = emitted.get(i).block();
            if (block.code()) {
                if (collected + block.wordCount() > target * 1.5) {
                    break;
                }
                overlap.addFirst(new Piece(block, true));
                collected += block.wordCount();
                continue;
            }
            var sentences = TextMetrics.sentences(block.text());
            var taken = new ArrayList<String>();
            for (int s = sentences.size() - 1; s >= 0 && collected < target; s--) {
                var sentence = sentences.get(s);
                int size = TextMetrics.countWords(sentence);
                if (taken.isEmpty() && collected == 0 && size > 2 * target) {
                    sentence = TextMetrics.lastWords(sentence, target);
                    size = target;
                }
                taken.addFirst(sentence);
                collected += size;
            }
            if (!taken.isEmpty()) {
                overlap.addFirst(new Piece(block.withText(String.join(" ", taken)), true));
            }
        }
        return overlap;
    }

    private Chunk toChunk(Section section, List<Piece> pieces, int chunkIndex) {
        var text = new StringBuilder();
        for (Piece piece : pieces) {
            if (!text.isEmpty()) {
                text.append("\n\n");
            }
            text.append(piece.block().code() ? FENCE + "\n" + piece.block().text() + "\n" + FENCE : piece.block().text());
        }
        var pages = pieces.stream().map(Piece::block).filter(block -> block.start() != null).toList();
        PageRef first = pages.stream().map(Block::start).min(Comparator.comparingInt(PageRef::pdfPage)).orElse(null);
        PageRef last = pages.stream().map(Block::end).max(Comparator.comparingInt(PageRef::pdfPage)).orElse(null);
        var metadata = new ChunkMetadata(
                section.sourceType(),
                section.sourceId(),
                section.title(),
                section.chapter(),
                section.section(),
                first == null ? null : first.label(),
                last == null ? null : last.label(),
                first == null ? null : first.pdfPage(),
                last == null ? null : last.pdfPage(),
                section.url(),
                pieces.stream().anyMatch(piece -> piece.block().code()),
                chunkIndex,
                words(pieces));
        return new Chunk(text.toString(), metadata);
    }

    private static int words(List<Piece> pieces) {
        return pieces.stream().mapToInt(Piece::words).sum();
    }

    /** Bloc placé dans un chunk ; {@code overlap} indique qu'il est repris du chunk précédent. */
    private record Piece(Block block, boolean overlap) {

        int words() {
            return block.wordCount();
        }
    }

    private record Split(Block head, Block tail) {
    }
}
