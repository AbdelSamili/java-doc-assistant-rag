package com.javadocassistant.ingestion.markdown;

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

public class DevJavaMarkdownReaderTest {

    public static final String PAGE_WITH_SLUG = """
            ---
            id: fake.widgets
            title: Building Widgets
            slug: learn/widgets
            type: tutorial
            toc:
            - Creating a Widget {creating}
            description: "A fake tutorial written for tests."
            ---

            Widgets are the building blocks of the fake toolkit.

            <a id="creating">&nbsp;</a>
            ## Creating a Widget

            Use the [widget factory](/learn/factory) to create a widget.
            <div class="note">Remember to close the widget.</div>

            ```java
            Widget widget = Widget.create("first");

            widget.close();
            ```

            ### Widget Names
            A name is <strong>required</strong>.
            """;

    public static final String PAGE_WITHOUT_SLUG = """
            ---
            title: Widget FAQ
            ---
            ## Why widgets?
            Because gadgets are too big.
            """;

    @TempDir
    static Path learn;

    private static SourceDocument document;

    @BeforeAll
    static void readPages() throws IOException {
        var tutorialDir = Files.createDirectories(learn.resolve("01_tutorial").resolve("02_widget_basics"));
        Files.writeString(tutorialDir.resolve("01_building-widgets.md"), PAGE_WITH_SLUG);
        var faqDir = Files.createDirectories(learn.resolve("03_faq"));
        Files.writeString(faqDir.resolve("index.md"), PAGE_WITHOUT_SLUG);
        Files.writeString(tutorialDir.resolve("placeholder.txt"), "placeholder");
        document = new DevJavaMarkdownReader().read(learn);
    }

    @Test
    void readsAllFilesAsOfficialDocumentation() {
        assertThat(document.sourceType()).isEqualTo(SourceType.OFFICIAL_DOC);
        assertThat(document.unitsRead()).isEqualTo(3);
        assertThat(document.unitsDiscarded()).isZero();
    }

    @Test
    void removesFrontMatterAndSiteSpecificMarkup() {
        var text = String.join("\n", document.sections().stream()
                .flatMap(section -> section.blocks().stream()).map(Block::text).toList());
        assertThat(text).doesNotContain("slug:", "toc:", "---", "<a id", "&nbsp;", "<div", "<strong>", "](/learn");
        assertThat(text).contains("Use the widget factory to create a widget.", "A name is required.");
    }

    @Test
    void buildsPublicUrlsWithAnchors() {
        assertThat(section("")).extracting(Section::url).isEqualTo("https://dev.java/learn/widgets/");
        assertThat(section("Creating a Widget").url()).isEqualTo("https://dev.java/learn/widgets/#creating");
        assertThat(section("Widget Names").url()).isEqualTo("https://dev.java/learn/widgets/#widget-names");
    }

    @Test
    void derivesUrlFromPathWithoutNumericPrefixesWhenThereIsNoSlug() {
        assertThat(section("Why widgets?").url()).isEqualTo("https://dev.java/learn/faq/#why-widgets");
        assertThat(DevJavaMarkdownReader.derivedPath(Path.of("01_tutorial", "02_widget_basics", "03_first_steps.md")))
                .isEqualTo("learn/tutorial/widget-basics/first-steps/");
    }

    @Test
    void keepsFencedCodeBlockWholeIncludingBlankLines() {
        var code = section("Creating a Widget").blocks().stream().filter(Block::code).toList();
        assertThat(code).hasSize(1);
        assertThat(code.getFirst().text()).isEqualTo("Widget widget = Widget.create(\"first\");\n\nwidget.close();");
    }

    @Test
    void fillsTitleAndChapterMetadata() {
        var creating = section("Creating a Widget");
        assertThat(creating.title()).isEqualTo("Building Widgets");
        assertThat(creating.chapter()).isEqualTo("Widget basics");
        assertThat(creating.sourceId()).isEqualTo("dev.java/01_tutorial/02_widget_basics/01_building-widgets.md");
    }

    private static Section section(String heading) {
        return document.sections().stream()
                .filter(section -> section.section().equals(heading))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Section absente : " + heading));
    }
}
