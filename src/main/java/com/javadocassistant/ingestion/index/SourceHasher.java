package com.javadocassistant.ingestion.index;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Empreintes SHA-256 des fichiers sources, pour savoir si le corpus a changé. */
public final class SourceHasher {

    private SourceHasher() {
    }

    /** Empreinte de chaque fichier, indexée par son chemin relatif à {@code root} (séparateur /). */
    public static Map<String, String> hashAll(Path root, List<Path> files) throws IOException {
        var hashes = new TreeMap<String, String>();
        for (Path file : files) {
            hashes.put(root.relativize(file).toString().replace('\\', '/'), sha256(file));
        }
        return hashes;
    }

    public static String sha256(Path file) throws IOException {
        try (InputStream input = Files.newInputStream(file)) {
            var digest = MessageDigest.getInstance("SHA-256");
            var buffer = new byte[64 * 1024];
            for (int read = input.read(buffer); read >= 0; read = input.read(buffer)) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 indisponible", impossible);
        }
    }
}
