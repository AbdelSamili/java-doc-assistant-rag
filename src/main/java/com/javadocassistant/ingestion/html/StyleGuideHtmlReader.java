package com.javadocassistant.ingestion.html;

import com.javadocassistant.ingestion.model.Block;
import com.javadocassistant.ingestion.model.Section;
import com.javadocassistant.ingestion.model.SourceDocument;
import com.javadocassistant.ingestion.model.SourceType;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/**
 * Lit le Google Java Style Guide (HTML) : une section par titre {@code h2} à {@code h5},
 * avec l'URL publique et l'ancre de la section ; les {@code <pre>} deviennent des blocs de code.
 */
public final class StyleGuideHtmlReader {

    public static final String PAGE_URL = "https://google.github.io/styleguide/javaguide.html";
    public static final String TITLE = "Google Java Style Guide";
    private static final String SECTION_HEADINGS = "h2, h3, h4, h5";

    public SourceDocument read(Path file) throws IOException {
        Document document = Jsoup.parse(file.toFile(), "UTF-8", PAGE_URL);
        var sourceId = file.getFileName().toString();
        var sections = new ArrayList<Section>();
        String chapter = "";
        for (Element heading : document.select(SECTION_HEADINGS)) {
            var headingText = heading.text().strip();
            if (heading.normalName().equals("h2")) {
                chapter = headingText;
            }
            var blocks = contentUntilNextHeading(heading);
            if (!blocks.isEmpty()) {
                var url = PAGE_URL + "#" + anchorOf(heading);
                sections.add(new Section(SourceType.STYLE_GUIDE, sourceId, TITLE, chapter, headingText, url, blocks));
            }
        }
        return new SourceDocument(sourceId, SourceType.STYLE_GUIDE, sections, 1, 0);
    }

    /**
     * Ancre publique : le guide place avant chaque titre une ancre historique
     * ({@code <p><a id="s3.3.1-wildcard-imports"></a></p>}), utilisée de préférence à l'id du titre.
     */
    static String anchorOf(Element heading) {
        Element previous = heading.previousElementSibling();
        if (previous != null && previous.text().isBlank()) {
            var legacy = previous.selectFirst("a[id]");
            if (legacy != null) {
                return legacy.id();
            }
        }
        return heading.id();
    }

    private static List<Block> contentUntilNextHeading(Element heading) {
        var blocks = new ArrayList<Block>();
        for (Element sibling = heading.nextElementSibling(); sibling != null && !isHeading(sibling);
                sibling = sibling.nextElementSibling()) {
            addBlocks(sibling, blocks);
        }
        return blocks;
    }

    private static void addBlocks(Element element, List<Block> blocks) {
        if (element.normalName().equals("pre") || !element.select("pre").isEmpty()) {
            for (Element pre : element.normalName().equals("pre") ? List.of(element) : element.select("pre")) {
                var code = pre.wholeText().stripTrailing();
                if (!code.isBlank()) {
                    blocks.add(Block.code(code));
                }
            }
            return;
        }
        var text = switch (element.normalName()) {
            case "ul", "ol" -> element.select("> li").stream()
                    .map(item -> "- " + item.text())
                    .collect(Collectors.joining("\n"));
            case "table" -> element.select("tr").stream()
                    .map(row -> row.children().stream().map(Element::text).collect(Collectors.joining(" | ")))
                    .collect(Collectors.joining("\n"));
            default -> element.text();
        };
        if (!text.isBlank()) {
            blocks.add(Block.prose(text.strip()));
        }
    }

    private static boolean isHeading(Element element) {
        return element.normalName().matches("h[1-6]");
    }
}
