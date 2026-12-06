package com.javadocassistant.ingestion.index;

import com.javadocassistant.ingestion.model.Chunk;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;

/** Écrit les chunks dans un fichier JSONL lisible (métadonnées puis texte), pour les inspecter. */
public final class ChunksJsonlWriter {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    public void write(Path file, List<Chunk> chunks) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            for (Chunk chunk : chunks) {
                var line = new LinkedHashMap<String, Object>();
                line.put("id", EmbeddingIndexer.idOf(chunk));
                line.putAll(chunk.metadata().toMap());
                line.put("text", chunk.text());
                writer.write(JSON.writeValueAsString(line));
                writer.newLine();
            }
        }
    }
}
