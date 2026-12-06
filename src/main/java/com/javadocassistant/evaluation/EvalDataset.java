package com.javadocassistant.evaluation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;

/** Jeu d'évaluation lu depuis {@code eval/questions.json}. */
public record EvalDataset(String description, List<EvalQuestion> questions) {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    public EvalDataset {
        questions = questions == null ? List.of() : List.copyOf(questions);
        var ids = new HashSet<String>();
        for (EvalQuestion question : questions) {
            if (!ids.add(question.id())) {
                throw new IllegalArgumentException("Identifiant de question en double : " + question.id());
            }
        }
    }

    public static EvalDataset load(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new IOException("Jeu d'évaluation introuvable : " + file);
        }
        return JSON.readValue(file.toFile(), EvalDataset.class);
    }
}
