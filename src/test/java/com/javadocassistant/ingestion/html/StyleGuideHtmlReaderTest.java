package com.javadocassistant.ingestion.html;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.ingestion.model.Block;
import com.javadocassistant.ingestion.model.Section;
import com.javadocassistant.ingestion.model.SourceDocument;
import com.javadocassistant.ingestion.model.SourceType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class StyleGuideHtmlReaderTest {

    public static final String FAKE_GUIDE = """
            <html><body><div id="content">
            <h1 id="fake-style-guide">Fake Style Guide</h1>
            <p><a id="s1-widgets"></a></p>
            <h2 id="1-widgets">1 Widgets</h2>
            <p>Widgets follow the rules below.</p>
            <p><a id="s1.1-widget-names"></a></p>
            <h3 id="11-widget-names">1.1 Widget names</h3>
            <p>Widget names use <code>UpperCamelCase</code>.</p>
            <ul><li>Short names</li><li>Clear names</li></ul>
            <div class="language-java highlighter-rouge"><div class="highlight"><pre class="highlight"><code>class GoodWidget {
              void run() {}
            }
            </code></pre></div></div>
            <h3 id="12-widget-size">1.2 Widget size</h3>
            <p>A widget fits on one screen.</p>
            </div></body></html>
            """;

    @TempDir
    static Path tempDir;

    private static SourceDocument document;

    @BeforeAll
    static void readGuide() throws IOException {
        var file = Files.writeString(tempDir.resolve("fakeguide.html"), FAKE_GUIDE);
        document = new StyleGuideHtmlReader().read(file);
    }

    @Test
    void createsOneSectionPerHeading() {
        assertThat(document.sourceType()).isEqualTo(SourceType.STYLE_GUIDE);
        assertThat(document.unitsRead()).isEqualTo(1);
        assertThat(document.sections()).extracting(Section::section)
                .containsExactly("1 Widgets", "1.1 Widget names", "1.2 Widget size");
        assertThat(document.sections()).allSatisfy(section -> {
            assertThat(section.chapter()).isEqualTo("1 Widgets");
            assertThat(section.title()).isEqualTo(StyleGuideHtmlReader.TITLE);
        });
    }

    @Test
    void prefersTheLegacyAnchorPlacedBeforeTheHeading() {
        assertThat(document.sections()).extracting(Section::url).containsExactly(
                StyleGuideHtmlReader.PAGE_URL + "#s1-widgets",
                StyleGuideHtmlReader.PAGE_URL + "#s1.1-widget-names",
                StyleGuideHtmlReader.PAGE_URL + "#12-widget-size");
    }

    @Test
    void turnsPreIntoASingleCodeBlockAndListsIntoText() {
        var names = document.sections().get(1);
        assertThat(names.blocks()).extracting(Block::code).containsExactly(false, false, true);
        assertThat(names.blocks().get(1).text()).isEqualTo("- Short names\n- Clear names");
        assertThat(names.blocks().get(2).text()).contains("class GoodWidget {", "void run() {}", "}");
    }
}
