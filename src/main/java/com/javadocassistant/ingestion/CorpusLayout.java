package com.javadocassistant.ingestion;

import com.javadocassistant.config.AssistantProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Emplacements attendus des sources dans le dossier du corpus ({@code data/raw}).
 *
 * @param excludedSources livres ou style guide présents mais ignorés, désignés par leur nom de fichier
 *                        ou leur chemin relatif au corpus (casse ignorée)
 */
public record CorpusLayout(Path root, Set<String> excludedSources) {

    public CorpusLayout {
        Objects.requireNonNull(root, "root");
        excludedSources = excludedSources == null ? Set.of()
                : excludedSources.stream().map(CorpusLayout::normalize).collect(Collectors.toUnmodifiableSet());
    }

    public CorpusLayout(Path root) {
        this(root, Set.of());
    }

    /** Corpus décrit par {@code assistant.corpus.path} et {@code assistant.ingestion.excluded-sources}. */
    public static CorpusLayout from(AssistantProperties properties) {
        return new CorpusLayout(Path.of(properties.corpus().path()),
                Set.copyOf(properties.ingestion().excludedSources()));
    }

    /** Livres PDF à ingérer, sans les sources exclues. */
    public List<Path> books() throws IOException {
        return allBooks().stream().filter(book -> !isExcluded(book)).toList();
    }

    public Optional<Path> styleGuide() {
        var file = root.resolve("styleguide").resolve("javaguide.html");
        return Files.isRegularFile(file) && !isExcluded(file) ? Optional.of(file) : Optional.empty();
    }

    public Optional<Path> devJavaLearnDirectory() {
        var directory = root.resolve("devjava").resolve("app").resolve("pages").resolve("learn");
        return Files.isDirectory(directory) ? Optional.of(directory) : Optional.empty();
    }

    /** Fichiers présents dans le corpus mais ignorés à cause de la configuration, en chemin relatif. */
    public List<String> excludedFilesPresent() throws IOException {
        var candidates = new ArrayList<>(allBooks());
        var guide = root.resolve("styleguide").resolve("javaguide.html");
        if (Files.isRegularFile(guide)) {
            candidates.add(guide);
        }
        return candidates.stream().filter(this::isExcluded).map(this::relative).toList();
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

    private List<Path> allBooks() throws IOException {
        var directory = root.resolve("books");
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(path -> path.toString().toLowerCase(Locale.ROOT).endsWith(".pdf")).sorted().toList();
        }
    }

    private boolean isExcluded(Path file) {
        return excludedSources.contains(normalize(file.getFileName().toString()))
                || excludedSources.contains(normalize(relative(file)));
    }

    private String relative(Path file) {
        return root.relativize(file).toString().replace('\\', '/');
    }

    private static String normalize(String name) {
        return name.strip().replace('\\', '/').toLowerCase(Locale.ROOT);
    }
}
