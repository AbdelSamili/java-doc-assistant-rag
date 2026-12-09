package com.javadocassistant.generation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cache disque des réponses valides : un fichier JSON par clé. La clé est le SHA-256 de la question
 * normalisée, des identifiants des passages (dans l'ordre), du modèle et de la version du prompt.
 * Sur disque car le profil {@code ask} démarre un nouveau processus à chaque question.
 */
public final class AnswerCache {

    /** À incrémenter quand le prompt ou le schéma change : les anciennes réponses ne servent plus. */
    static final int PROMPT_VERSION = 3; // 2 : bestPractice, recommandations, pitfalls ; 3 : refus, code autonome, blocs obligatoires

    private static final Logger log = LoggerFactory.getLogger(AnswerCache.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final Path directory;

    public AnswerCache(Path directory) {
        this.directory = directory;
    }

    /** Réponse mise en cache, avec le nombre de références retirées lors de sa validation. */
    public record Entry(String question, String model, List<String> passageIds, String createdAt,
                        StructuredAnswer answer, int removedCitations) {
    }

    public static String key(String question, List<String> passageIds, String model) {
        var material = "v" + PROMPT_VERSION + "\n" + model + "\n" + normalize(question) + "\n"
                + String.join("\n", passageIds);
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(material.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    /** Minuscules, espaces réduits, ponctuation finale retirée : « What is X ? » = « what is x ». */
    static String normalize(String question) {
        return Normalizer.normalize(question, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .strip()
                .replaceAll("[\\s?!.;:]+$", "");
    }

    public Optional<Entry> find(String key) {
        var file = file(key);
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(JSON.readValue(file.toFile(), Entry.class));
        } catch (JacksonException e) {
            log.warn("Entrée de cache illisible, ignorée : {} ({})", file, e.getOriginalMessage());
            return Optional.empty();
        }
    }

    /** Toutes les entrées lisibles, quelle que soit la version du prompt (export RAGAS : passages d'anciennes réponses). */
    public List<Entry> entries() {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (var files = Files.list(directory)) {
            return files.filter(f -> f.getFileName().toString().endsWith(".json"))
                    .map(f -> find(f.getFileName().toString().replaceFirst("\\.json$", "")))
                    .flatMap(Optional::stream)
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Lecture du cache impossible : " + directory, e);
        }
    }

    public void put(String key, String question, String model, List<String> passageIds, StructuredAnswer answer,
            int removedCitations) {
        var entry = new Entry(question, model, List.copyOf(passageIds), Instant.now().toString(), answer,
                removedCitations);
        try {
            Files.createDirectories(directory);
            var temporary = Files.createTempFile(directory, key, ".tmp");
            JSON.writeValue(temporary.toFile(), entry);
            Files.move(temporary, file(key), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("Écriture du cache impossible : " + directory, e);
        }
    }

    private Path file(String key) {
        return directory.resolve(key + ".json");
    }
}
