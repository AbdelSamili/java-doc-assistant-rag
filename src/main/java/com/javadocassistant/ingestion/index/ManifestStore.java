package com.javadocassistant.ingestion.index;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Lecture et écriture du manifeste de l'index en JSON. */
public final class ManifestStore {

    private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    private final Path file;

    public ManifestStore(Path file) {
        this.file = file;
    }

    public Optional<IndexManifest> load() {
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(JSON.readValue(file.toFile(), IndexManifest.class));
        } catch (JacksonException unreadable) {
            return Optional.empty();
        }
    }

    public void save(IndexManifest manifest) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Files.writeString(file, JSON.writeValueAsString(manifest));
    }
}
