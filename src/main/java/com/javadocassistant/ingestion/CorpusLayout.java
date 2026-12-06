package com.javadocassistant.ingestion;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Emplacements attendus des sources dans le dossier du corpus ({@code data/raw}). */
public record CorpusLayout(Path root) {

    public List<Path> books() throws IOException {
        var directory = root.resolve("books");
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(path -> path.toString().toLowerCase().endsWith(".pdf")).sorted().toList();
        }
    }

    public Optional<Path> styleGuide() {
        var file = root.resolve("styleguide").resolve("javaguide.html");
        return Files.isRegularFile(file) ? Optional.of(file) : Optional.empty();
    }

    public Optional<Path> devJavaLearnDirectory() {
        var directory = root.resolve("devjava").resolve("app").resolve("pages").resolve("learn");
        return Files.isDirectory(directory) ? Optional.of(directory) : Optional.empty();
    }

    /** Tous les fichiers lus par l'ingestion, pour calculer les empreintes du manifeste. */
    public List<Path> allSourceFiles() throws IOException {
        var files = new ArrayList<>(books());
        styleGuide().ifPresent(files::add);
        if (devJavaLearnDirectory().isPresent()) {
            try (Stream<Path> walk = Files.walk(devJavaLearnDirectory().get())) {
                walk.filter(Files::isRegularFile)
                        .filter(path -> path.toString().endsWith(".md") || path.toString().endsWith(".txt"))
                        .sorted()
                        .forEach(files::add);
            }
        }
        return files;
    }
}
