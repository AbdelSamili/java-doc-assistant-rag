package com.javadocassistant.ingestion.pdf;

import com.javadocassistant.ingestion.model.Block;
import com.javadocassistant.ingestion.model.PageRef;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Regroupe les lignes d'une page en blocs : lignes de code consécutives en un bloc de code,
 * lignes de texte en paragraphes (césures recollées).
 */
public final class PdfBlockAssembler {

    private static final Pattern SENTENCE_END = Pattern.compile("[.!?:;\"”)]\\s*$");

    public List<Block> assemble(List<PdfLine> lines, PageRef page) {
        var blocks = new ArrayList<Block>();
        var current = new StringBuilder();
        Boolean currentIsCode = null;
        for (PdfLine line : lines) {
            boolean startsNewBlock = currentIsCode == null
                    || currentIsCode != line.code()
                    || (!line.code() && line.paragraphStart());
            if (startsNewBlock) {
                addBlock(blocks, current, currentIsCode, page);
                current.setLength(0);
                currentIsCode = line.code();
                current.append(line.code() ? line.text() : line.text().strip());
            } else if (line.code()) {
                current.append('\n').append(line.text());
            } else {
                var joined = HyphenationJoiner.join(current.toString(), line.text());
                current.setLength(0);
                current.append(joined);
            }
        }
        addBlock(blocks, current, currentIsCode, page);
        return blocks;
    }

    /**
     * Fusionne un bloc avec celui qui le suit à la page suivante quand il s'agit de la suite :
     * code suivi de code, ou paragraphe sans ponctuation finale suivi d'une minuscule.
     */
    public static Block mergeIfContinued(Block previous, Block next) {
        if (previous.code() && next.code()) {
            return new Block(previous.text() + "\n" + next.text(), true, previous.start(), next.end());
        }
        if (!previous.code() && !next.code()
                && !SENTENCE_END.matcher(previous.text()).find()
                && !next.text().isEmpty() && Character.isLowerCase(next.text().codePointAt(0))) {
            return new Block(HyphenationJoiner.join(previous.text(), next.text()), false, previous.start(), next.end());
        }
        return null;
    }

    private static void addBlock(List<Block> blocks, StringBuilder text, Boolean code, PageRef page) {
        if (code == null) {
            return;
        }
        var content = code ? text.toString().stripTrailing() : HyphenationJoiner.removeSoftHyphens(text.toString()).strip();
        if (!content.isBlank()) {
            blocks.add(new Block(content, code, page, page));
        }
    }
}
