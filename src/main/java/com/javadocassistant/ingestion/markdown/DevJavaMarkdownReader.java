package com.javadocassistant.ingestion.markdown;

import com.javadocassistant.ingestion.model.Block;
import com.javadocassistant.ingestion.model.Section;
import com.javadocassistant.ingestion.model.SourceDocument;
import com.javadocassistant.ingestion.model.SourceType;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jsoup.parser.Parser;

/**
 * Lit les tutoriels dev.java (Markdown) : retire l'en-tête YAML et les balises propres au site,
 * découpe par titre ({@code #} à {@code ###}), garde les blocs ``` entiers et construit
 * l'URL publique de chaque section.
 */
public final class DevJavaMarkdownReader {

    public static final String SOURCE_ID = "dev.java";
    static final String BASE_URL = "https://dev.java/";

    private static final Pattern NUMERIC_PREFIX = Pattern.compile("^\\d+_");
    private static final Pattern FENCE = Pattern.compile("^\\s*(```|~~~)");
    private static final Pattern ANCHOR_ONLY = Pattern.compile("^\\s*<a\\s+id=\"([^\"]+)\"[^>]*>.*?</a>\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s+(.+?)\\s*#*\\s*$");
    private static final Pattern IMAGE = Pattern.compile("!\\[[^\\]]*]\\([^)]*\\)");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]+)]\\([^)]*\\)");
    /** Balises de bloc : remplacées par une espace pour ne pas coller deux mots. */
    private static final Pattern BLOCK_TAG = Pattern.compile(
            "</?(p|div|br|hr|figure|figcaption|img|children|ul|ol|li|table|thead|tbody"
                    + "|tr|td|th|iframe|center|h[1-6]|video|source|blockquote)\\b[^>]*>",
            Pattern.CASE_INSENSITIVE);
    /** Balises en ligne : retirées sans espace (« <strong>required</strong>. » donne « required. »). */
    private static final Pattern INLINE_TAG = Pattern.compile(
            "</?(a|span|strong|em|b|i|u|sup|sub|code|kbd)\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern SPACES = Pattern.compile("[ \\t\\u00A0]+");
    private static final int MAX_SECTION_HEADING_LEVEL = 3;

    public SourceDocument read(Path learnDirectory) throws IOException {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(learnDirectory)) {
            files = walk.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".md") || path.toString().endsWith(".txt"))
                    .sorted()
                    .toList();
        }
        var sections = new ArrayList<Section>();
        for (Path file : files) {
            if (file.toString().endsWith(".md")) {
                sections.addAll(readPage(learnDirectory, file));
            }
        }
        return new SourceDocument(SOURCE_ID, SourceType.OFFICIAL_DOC, sections, files.size(), 0);
    }

    List<Section> readPage(Path learnDirectory, Path file) throws IOException {
        var lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        var frontMatter = FrontMatter.parse(lines);
        var relative = learnDirectory.relativize(file);
        var title = frontMatter.get("title").orElse(humanize(stem(file.getFileName().toString())));
        var pageUrl = frontMatter.get("slug")
                .map(slug -> BASE_URL + trimSlashes(slug) + "/")
                .orElseGet(() -> BASE_URL + derivedPath(relative));
        var chapter = relative.getParent() == null ? "Learn" : humanize(relative.getParent().getFileName().toString());
        var sourceId = SOURCE_ID + "/" + relative.toString().replace('\\', '/');

        var parser = new PageParser(sourceId, title, chapter, pageUrl);
        for (String line : lines.subList(frontMatter.bodyStart(), lines.size())) {
            parser.accept(line);
        }
        return parser.finish();
    }

    /** URL déduite du chemin quand l'en-tête n'a pas de slug : préfixes numériques retirés. */
    static String derivedPath(Path relative) {
        var segments = new ArrayList<String>();
        segments.add("learn");
        for (Path part : relative) {
            var name = NUMERIC_PREFIX.matcher(part.toString()).replaceFirst("");
            if (name.endsWith(".md")) {
                name = stem(name);
                if (name.equals("index")) {
                    continue;
                }
            }
            segments.add(name.replace('_', '-'));
        }
        return String.join("/", segments) + "/";
    }

    static String cleanInline(String line) {
        var text = IMAGE.matcher(line).replaceAll("");
        text = LINK.matcher(text).replaceAll(match -> Matcher.quoteReplacement(match.group(1)));
        text = BLOCK_TAG.matcher(text).replaceAll(" ");
        text = INLINE_TAG.matcher(text).replaceAll("");
        text = Parser.unescapeEntities(text, false);
        return SPACES.matcher(text).replaceAll(" ").strip();
    }

    static String slugify(String heading) {
        return heading.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "-").replaceAll("(^-|-$)", "");
    }

    private static String humanize(String name) {
        var words = NUMERIC_PREFIX.matcher(name).replaceFirst("").replace('_', ' ').replace('-', ' ').strip();
        return words.isEmpty() ? name : Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    private static String stem(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? fileName : fileName.substring(0, dot);
    }

    private static String trimSlashes(String slug) {
        return slug.replaceAll("(^/+|/+$)", "");
    }

    /** Analyse ligne à ligne d'une page : sections, paragraphes et blocs de code. */
    private static final class PageParser {

        private final String sourceId;
        private final String title;
        private final String chapter;
        private final String pageUrl;
        private final List<Section> sections = new ArrayList<>();
        private List<Block> blocks = new ArrayList<>();
        private String sectionTitle = "";
        private String sectionUrl;
        private String pendingAnchor;
        private final StringBuilder paragraph = new StringBuilder();
        private StringBuilder code;

        PageParser(String sourceId, String title, String chapter, String pageUrl) {
            this.sourceId = sourceId;
            this.title = title;
            this.chapter = chapter;
            this.pageUrl = pageUrl;
            this.sectionUrl = pageUrl;
        }

        void accept(String line) {
            if (code != null) {
                if (FENCE.matcher(line).find()) {
                    blocks.add(Block.code(code.toString().stripTrailing()));
                    code = null;
                } else {
                    code.append(line).append('\n');
                }
                return;
            }
            if (FENCE.matcher(line).find()) {
                flushParagraph();
                code = new StringBuilder();
                return;
            }
            var anchor = ANCHOR_ONLY.matcher(line);
            if (anchor.matches()) {
                pendingAnchor = anchor.group(1);
                return;
            }
            var heading = HEADING.matcher(line);
            if (heading.matches() && heading.group(1).length() <= MAX_SECTION_HEADING_LEVEL) {
                startSection(cleanInline(heading.group(2)));
                return;
            }
            if (line.isBlank()) {
                flushParagraph();
                return;
            }
            var cleaned = heading.matches() ? cleanInline(heading.group(2)) : cleanInline(line);
            if (!cleaned.isEmpty()) {
                paragraph.append(paragraph.isEmpty() ? "" : "\n").append(cleaned);
            }
        }

        List<Section> finish() {
            if (code != null) {
                blocks.add(Block.code(code.toString().stripTrailing()));
                code = null;
            }
            closeSection();
            return sections;
        }

        private void startSection(String heading) {
            closeSection();
            sectionTitle = heading;
            var anchor = pendingAnchor != null ? pendingAnchor : slugify(heading);
            sectionUrl = pageUrl + "#" + anchor;
            pendingAnchor = null;
        }

        private void flushParagraph() {
            if (!paragraph.isEmpty()) {
                blocks.add(Block.prose(paragraph.toString()));
                paragraph.setLength(0);
            }
        }

        private void closeSection() {
            flushParagraph();
            if (!blocks.isEmpty()) {
                sections.add(new Section(SourceType.OFFICIAL_DOC, sourceId, title, chapter, sectionTitle, sectionUrl, blocks));
            }
            blocks = new ArrayList<>();
        }
    }
}
