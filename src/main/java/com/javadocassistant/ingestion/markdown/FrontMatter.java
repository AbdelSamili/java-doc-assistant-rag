package com.javadocassistant.ingestion.markdown;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * En-tête YAML d'une page dev.java (entre deux lignes {@code ---}). Seules les clés simples
 * de premier niveau sont lues ({@code title}, {@code slug}…), le reste est ignoré.
 *
 * @param bodyStart index de la première ligne du contenu après l'en-tête
 */
public record FrontMatter(Map<String, String> values, int bodyStart) {

    private static final String DELIMITER = "---";

    public static FrontMatter parse(List<String> lines) {
        if (lines.isEmpty() || !lines.getFirst().strip().equals(DELIMITER)) {
            return new FrontMatter(Map.of(), 0);
        }
        var values = new LinkedHashMap<String, String>();
        for (int i = 1; i < lines.size(); i++) {
            var line = lines.get(i);
            if (line.strip().equals(DELIMITER)) {
                return new FrontMatter(values, i + 1);
            }
            int colon = line.indexOf(':');
            if (colon > 0 && !Character.isWhitespace(line.charAt(0)) && !line.startsWith("-")) {
                var value = unquote(line.substring(colon + 1).strip());
                if (!value.isEmpty()) {
                    values.put(line.substring(0, colon).strip(), value);
                }
            }
        }
        return new FrontMatter(Map.of(), 0);
    }

    public Optional<String> get(String key) {
        return Optional.ofNullable(values.get(key));
    }

    private static String unquote(String value) {
        if (value.length() >= 2
                && ((value.startsWith("\"") && value.endsWith("\"")) || (value.startsWith("'") && value.endsWith("'")))) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }
}
