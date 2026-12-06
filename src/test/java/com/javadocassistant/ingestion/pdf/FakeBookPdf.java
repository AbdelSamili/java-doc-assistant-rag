package com.javadocassistant.ingestion.pdf;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;

/**
 * Génère un petit livre PDF factice (texte inventé pour les tests) :
 * <ul>
 *   <li>5 pages ; en-tête « Widget Handbook » répété ; numéro imprimé = numéro physique + 10, seul en pied de page ;</li>
 *   <li>page 1 : chapitre 1, un mot coupé par une césure (« encap- » / « sulation ») ;</li>
 *   <li>page 2 : texte puis titre « Section 1.1 Gadgets » au milieu de la page, suivi de code en Courier ;</li>
 *   <li>page 3 : suite de la section ; page 4 : chapitre 2 ;</li>
 *   <li>page 5 : page illisible (police sans correspondance Unicode : caractères de zone privée).</li>
 * </ul>
 * Signets : « Chapter 1 Basics » (p. 1) › « Section 1.1 Gadgets » (p. 2), « Chapter 2 Advanced » (p. 4).
 * {@link #create(Path, String)} change le titre du signet de la section (faute de frappe, titre absent).
 */
public final class FakeBookPdf {

    public static final int PAGE_OFFSET = 10;
    public static final String HEADER = "Widget Handbook";
    public static final String CHAPTER_1 = "Chapter 1 Basics";
    public static final String SECTION_1_1 = "Section 1.1 Gadgets";
    public static final String CHAPTER_2 = "Chapter 2 Advanced";
    public static final List<String> CODE_LINES = List.of(
            "public final class Gadget {",
            "    private final String label;",
            "    public Gadget(String label) { this.label = label; }",
            "}");

    private static final float LEFT = 72;
    private static final float TOP = 740;
    private static final float LEADING = 14;

    private FakeBookPdf() {
    }

    public static Path create(Path file) throws IOException {
        return create(file, SECTION_1_1);
    }

    /** Même livre, mais le signet de la section 1.1 porte {@code sectionBookmark} (le texte ne change pas). */
    public static Path create(Path file, String sectionBookmark) throws IOException {
        var regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        var mono = new PDType1Font(Standard14Fonts.FontName.COURIER);
        try (var document = new PDDocument()) {
            var pages = new PDPage[5];
            for (int i = 0; i < pages.length; i++) {
                pages[i] = new PDPage();
                document.addPage(pages[i]);
            }

            writePage(document, pages[0], 1, regular, mono, List.of(
                    text(CHAPTER_1),
                    blank(),
                    text("Widgets are small reusable parts that hide their state behind a clear"),
                    text("interface. This principle is called encap-"),
                    text("sulation and it keeps the parts easy to change."),
                    blank(),
                    text("A widget should do one thing well and expose a small surface."),
                    text("Large widgets are hard to test and hard to reuse in other places.")));

            writePage(document, pages[1], 2, regular, mono, List.of(
                    text("Before moving on, remember that small parts are easier to replace."),
                    blank(),
                    text(SECTION_1_1),
                    blank(),
                    text("A gadget is a widget with a label. Here is a minimal gadget:"),
                    code(CODE_LINES.get(0)),
                    code(CODE_LINES.get(1)),
                    code(CODE_LINES.get(2)),
                    code(CODE_LINES.get(3)),
                    blank(),
                    text("The label never changes after construction, so the gadget is safe to share.")));

            writePage(document, pages[2], 3, regular, mono, List.of(
                    text("Gadgets can be grouped in a gadget box that keeps them in order."),
                    text("Each box knows how many gadgets it holds and can list their labels.")));

            writePage(document, pages[3], 4, regular, mono, List.of(
                    text(CHAPTER_2),
                    blank(),
                    text("Advanced widgets combine several gadgets behind a single facade."),
                    text("The facade offers one simple entry point to a complex group of parts.")));

            writeUnreadablePage(document, pages[4]);

            addOutline(document, pages, sectionBookmark);
            document.save(file.toFile());
        }
        return file;
    }

    private static void writePage(PDDocument document, PDPage page, int physicalNumber, PDFont regular,
            PDFont mono, List<Line> lines) throws IOException {
        try (var content = new PDPageContentStream(document, page)) {
            content.beginText();
            content.setFont(regular, 10);
            content.newLineAtOffset(LEFT, TOP);
            content.showText(HEADER);
            content.newLineAtOffset(0, -2 * LEADING);
            for (Line line : lines) {
                if (line.text().isEmpty()) {
                    content.newLineAtOffset(0, -LEADING);
                    continue;
                }
                content.setFont(line.code() ? mono : regular, 11);
                content.showText(line.text());
                content.newLineAtOffset(0, -LEADING);
            }
            content.endText();

            content.beginText();
            content.setFont(regular, 10);
            content.newLineAtOffset(300, 40);
            content.showText(Integer.toString(physicalNumber + PAGE_OFFSET));
            content.endText();
        }
    }

    /** Police dont l'encodage renvoie des noms de glyphes de zone privée : le texte extrait est illisible. */
    private static void writeUnreadablePage(PDDocument document, PDPage page) throws IOException {
        var differences = new COSArray();
        differences.add(COSInteger.get('A'));
        for (int i = 0; i < 26; i++) {
            differences.add(COSName.getPDFName(String.format("uniE%03X", i + 1)));
        }
        var encoding = new COSDictionary();
        encoding.setItem(COSName.TYPE, COSName.ENCODING);
        encoding.setItem(COSName.BASE_ENCODING, COSName.WIN_ANSI_ENCODING);
        encoding.setItem(COSName.DIFFERENCES, differences);

        var fontDictionary = new COSDictionary();
        fontDictionary.setItem(COSName.TYPE, COSName.FONT);
        fontDictionary.setItem(COSName.SUBTYPE, COSName.TYPE1);
        fontDictionary.setName(COSName.BASE_FONT, "Helvetica");
        fontDictionary.setItem(COSName.ENCODING, encoding);

        var resources = new PDResources();
        COSName fontName = resources.add(new PDType1Font(fontDictionary));
        page.setResources(resources);
        var operators = "BT /" + fontName.getName() + " 12 Tf 72 700 Td (ABCDEFGHIJ KLMNOPQRS TUVWXYZ ABCDEF) Tj ET";
        page.setContents(new PDStream(document,
                new ByteArrayInputStream(operators.getBytes(StandardCharsets.US_ASCII))));
    }

    private static void addOutline(PDDocument document, PDPage[] pages, String sectionBookmark) {
        var outline = new PDDocumentOutline();
        document.getDocumentCatalog().setDocumentOutline(outline);
        var chapter1 = item(CHAPTER_1, pages[0]);
        chapter1.addLast(item(sectionBookmark, pages[1]));
        outline.addLast(chapter1);
        outline.addLast(item(CHAPTER_2, pages[3]));
    }

    private static PDOutlineItem item(String title, PDPage page) {
        var destination = new PDPageFitDestination();
        destination.setPage(page);
        var item = new PDOutlineItem();
        item.setTitle(title);
        item.setDestination(destination);
        return item;
    }

    private static Line text(String text) {
        return new Line(text, false);
    }

    private static Line code(String text) {
        return new Line(text, true);
    }

    private static Line blank() {
        return new Line("", false);
    }

    private record Line(String text, boolean code) {
    }
}
