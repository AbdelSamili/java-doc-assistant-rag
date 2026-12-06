package com.javadocassistant.ingestion.chunking;

import com.javadocassistant.ingestion.model.Block;
import com.javadocassistant.ingestion.model.Section;
import com.javadocassistant.ingestion.model.SourceType;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Prépare les sections d'une source avant le découpage :
 *
 * <ul>
 *   <li>écarte les chapitres et sections sans intérêt pour répondre (index, bibliographie, remerciements,
 *       table des matières...) ;</li>
 *   <li>coupe une section à partir d'un paragraphe-titre ignoré (ex. bibliographie en fin de chapitre,
 *       sans signet propre) ;</li>
 *   <li>fusionne une section trop courte avec la suivante du même chapitre, ou avec la précédente
 *       si c'est la dernière du chapitre ; les sections du style guide restent séparées par défaut,
 *       car chacune porte une règle distincte.</li>
 * </ul>
 */
public final class SectionPreparer {

    /** Un paragraphe plus long n'est jamais pris pour un titre. */
    private static final int MAX_HEADING_WORDS = 6;
    private static final String NAME_SEPARATOR = " ; ";
    private static final Pattern LEADING_NUMBERING = Pattern.compile("^[0-9]+(\\.[0-9]+)*\\.?\\s+");
    private static final Pattern TRAILING_PARENTHESIS = Pattern.compile("\\s*\\([^)]*\\)$");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^\\p{L}\\p{N}]+");

    private final int minSectionWords;
    private final boolean mergeStyleGuideSections;
    private final Set<String> ignoredTitles;

    public SectionPreparer(SectionParameters parameters) {
        Objects.requireNonNull(parameters, "parameters");
        this.minSectionWords = parameters.minSectionWords();
        this.mergeStyleGuideSections = parameters.mergeStyleGuideSections();
        this.ignoredTitles = parameters.ignoredTitles().stream()
                .map(SectionPreparer::normalize)
                .filter(title -> !title.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    public PreparedSections prepare(List<Section> sections) {
        var kept = new ArrayList<Section>();
        int ignored = 0;
        for (Section section : sections) {
            if (isIgnored(section.chapter()) || isIgnored(section.section())) {
                ignored++;
                continue;
            }
            var trimmed = withoutIgnoredTail(section);
            if (words(trimmed) > 0) {
                kept.add(trimmed);
            }
        }
        var merger = new Merger();
        kept.forEach(merger::accept);
        return new PreparedSections(merger.finish(), ignored, merger.merged);
    }

    /** Vrai si le titre (de chapitre ou de section) figure dans la liste des titres ignorés. */
    boolean isIgnored(String title) {
        return !ignoredTitles.isEmpty() && ignoredTitles.contains(normalize(title));
    }

    /** Retire le paragraphe-titre ignoré (ex. « Bibliography ») et tout ce qui le suit dans la section. */
    private Section withoutIgnoredTail(Section section) {
        var blocks = section.blocks();
        for (int i = 0; i < blocks.size(); i++) {
            Block block = blocks.get(i);
            if (!block.code() && block.wordCount() <= MAX_HEADING_WORDS && isIgnored(block.text())) {
                return copy(section, section.section(), section.url(), blocks.subList(0, i));
            }
        }
        return section;
    }

    /** Minuscules, sans numérotation de tête, sans parenthèse finale, ponctuation réduite à des espaces. */
    static String normalize(String title) {
        if (title == null) {
            return "";
        }
        var text = title.strip().replace('’', '\'');
        text = LEADING_NUMBERING.matcher(text).replaceFirst("");
        text = TRAILING_PARENTHESIS.matcher(text).replaceFirst("");
        return NON_ALPHANUMERIC.matcher(text.toLowerCase(Locale.ROOT)).replaceAll(" ").strip();
    }

    private static int words(Section section) {
        return section.blocks().stream().mapToInt(Block::wordCount).sum();
    }

    /** Vrai si les deux sections peuvent être fusionnées : même chapitre, et pas une règle du style guide. */
    private boolean mergeable(Section first, Section second) {
        if (!mergeStyleGuideSections
                && (first.sourceType() == SourceType.STYLE_GUIDE || second.sourceType() == SourceType.STYLE_GUIDE)) {
            return false;
        }
        return sameChapter(first, second);
    }

    private static boolean sameChapter(Section first, Section second) {
        return first.sourceId().equals(second.sourceId())
                && first.title().equals(second.title())
                && first.chapter().equals(second.chapter());
    }

    /** Section unique couvrant les deux : blocs à la suite, noms joints, URL de la première. */
    private static Section merge(Section first, Section second) {
        var names = Stream.of(first.section().split(NAME_SEPARATOR), second.section().split(NAME_SEPARATOR))
                .flatMap(Stream::of)
                .filter(name -> !name.isBlank())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        var blocks = new ArrayList<>(first.blocks());
        blocks.addAll(second.blocks());
        return copy(first, String.join(NAME_SEPARATOR, names), first.url() != null ? first.url() : second.url(), blocks);
    }

    private static Section copy(Section model, String name, String url, List<Block> blocks) {
        return new Section(model.sourceType(), model.sourceId(), model.title(), model.chapter(), name, url, blocks);
    }

    /** Fusionne au fil de l'eau ; une section courte attend la suivante, ou rejoint la précédente en fin de chapitre. */
    private final class Merger {

        private final List<Section> result = new ArrayList<>();
        private Section pending;
        private int merged;

        void accept(Section section) {
            if (pending != null && mergeable(pending, section) && words(pending) < minSectionWords) {
                pending = merge(pending, section);
                merged++;
                return;
            }
            flushPending();
            pending = section;
        }

        List<Section> finish() {
            flushPending();
            return List.copyOf(result);
        }

        private void flushPending() {
            if (pending == null) {
                return;
            }
            if (words(pending) < minSectionWords && !result.isEmpty() && mergeable(result.getLast(), pending)) {
                result.set(result.size() - 1, merge(result.getLast(), pending));
                merged++;
            } else {
                result.add(pending);
            }
            pending = null;
        }
    }

    /**
     * Sections prêtes à découper.
     *
     * @param ignored sections écartées car leur chapitre ou leur titre est dans la liste des titres ignorés
     * @param merged  fusions effectuées (une section courte absorbée = une fusion)
     */
    public record PreparedSections(List<Section> sections, int ignored, int merged) {

        public PreparedSections {
            sections = List.copyOf(sections);
        }
    }
}
