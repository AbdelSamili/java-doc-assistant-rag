package com.javadocassistant.service;

import com.javadocassistant.ingestion.index.IndexPaths;
import com.javadocassistant.ingestion.model.ChunkMetadata;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Liste des sources du corpus, lue une seule fois dans {@code chunks.jsonl} (même résultat avec le stockage en
 * mémoire ou PGVector, qui sont chargés depuis le même index). Seules les métadonnées sont gardées : le texte
 * des chunks n'est jamais conservé.
 */
public class CorpusCatalog {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final IndexPaths paths;
    private volatile List<SourceSummary> sources;

    public CorpusCatalog(IndexPaths paths) {
        this.paths = paths;
    }

    /** Sources triées par titre. @throws IndexNotAvailableException si l'index n'a pas été construit */
    public List<SourceSummary> sources() {
        var loaded = sources;
        if (loaded == null) {
            synchronized (this) {
                if (sources == null) {
                    sources = read();
                }
                loaded = sources;
            }
        }
        return loaded;
    }

    public int chunkCount() {
        return sources().stream().mapToInt(SourceSummary::chunkCount).sum();
    }

    private List<SourceSummary> read() {
        if (!Files.isRegularFile(paths.chunks())) {
            throw new IndexNotAvailableException("Index introuvable : lancer d'abord l'ingestion"
                    + " (mvn spring-boot:run -Dspring-boot.run.profiles=ingest).");
        }
        var counts = new LinkedHashMap<String, int[]>();
        var infos = new LinkedHashMap<String, String[]>();
        try (var lines = Files.lines(paths.chunks(), StandardCharsets.UTF_8)) {
            lines.filter(line -> !line.isBlank()).forEach(line -> {
                JsonNode node = JSON.readTree(line);
                var id = node.path(ChunkMetadata.SOURCE_ID).asString("");
                counts.computeIfAbsent(id, key -> new int[1])[0]++;
                infos.putIfAbsent(id, new String[] {node.path(ChunkMetadata.TITLE).asString(id),
                        node.path(ChunkMetadata.SOURCE_TYPE).asString("")});
            });
        } catch (IOException | RuntimeException e) {
            throw new IndexNotAvailableException("Index illisible : reconstruire avec l'ingestion"
                    + " (--assistant.ingestion.force-rebuild=true).", e);
        }
        Map<String, int[]> byId = counts;
        return byId.entrySet().stream()
                .map(entry -> new SourceSummary(entry.getKey(), infos.get(entry.getKey())[0],
                        infos.get(entry.getKey())[1], entry.getValue()[0]))
                .sorted(Comparator.comparing(SourceSummary::title, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
}
