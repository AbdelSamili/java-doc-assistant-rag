package com.javadocassistant.ingestion.model;

import dev.langchain4j.data.document.Metadata;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Métadonnées d'un chunk, nécessaires pour citer la source (livre + chapitre + page, ou URL).
 * Les champs de page sont null hors PDF, l'URL est null pour un livre.
 */
public record ChunkMetadata(
        SourceType sourceType,
        String sourceId,
        String title,
        String chapter,
        String section,
        String pageStart,
        String pageEnd,
        Integer pdfPageStart,
        Integer pdfPageEnd,
        String url,
        boolean hasCode,
        int chunkIndex,
        int wordCount) {

    public static final String SOURCE_TYPE = "source_type";
    public static final String SOURCE_ID = "source_id";
    public static final String TITLE = "title";
    public static final String CHAPTER = "chapter";
    public static final String SECTION = "section";
    public static final String PAGE_START = "page_start";
    public static final String PAGE_END = "page_end";
    public static final String PDF_PAGE_START = "pdf_page_start";
    public static final String PDF_PAGE_END = "pdf_page_end";
    public static final String URL = "url";
    public static final String HAS_CODE = "has_code";
    public static final String CHUNK_INDEX = "chunk_index";
    public static final String WORD_COUNT = "word_count";
    /**
     * Identifiant du chunk ({@code sourceId#chunkIndex}) pour les stockages dont les ids doivent être des UUID
     * (PGVector) ; absent de l'index JSON, où il sert directement d'id.
     */
    public static final String CHUNK_ID = "chunk_id";

    public ChunkMetadata {
        Objects.requireNonNull(sourceType, "sourceType");
        Objects.requireNonNull(sourceId, "sourceId");
        Objects.requireNonNull(title, "title");
        chapter = chapter == null ? "" : chapter;
        section = section == null ? "" : section;
    }

    /** Vue ordonnée des métadonnées, sans les valeurs absentes (pour le JSONL et l'index). */
    public Map<String, Object> toMap() {
        var map = new LinkedHashMap<String, Object>();
        map.put(SOURCE_TYPE, sourceType.label());
        map.put(SOURCE_ID, sourceId);
        map.put(TITLE, title);
        map.put(CHAPTER, chapter);
        map.put(SECTION, section);
        putIfPresent(map, PAGE_START, pageStart);
        putIfPresent(map, PAGE_END, pageEnd);
        putIfPresent(map, PDF_PAGE_START, pdfPageStart);
        putIfPresent(map, PDF_PAGE_END, pdfPageEnd);
        putIfPresent(map, URL, url);
        map.put(HAS_CODE, Boolean.toString(hasCode));
        map.put(CHUNK_INDEX, chunkIndex);
        map.put(WORD_COUNT, wordCount);
        return map;
    }

    /** Métadonnées LangChain4j (types acceptés : String et nombres ; le booléen est stocké en texte). */
    public Metadata toLangChainMetadata() {
        return Metadata.from(toMap());
    }

    private static void putIfPresent(Map<String, Object> map, String key, Object value) {
        if (value != null) {
            map.put(key, value);
        }
    }
}
