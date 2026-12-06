package com.javadocassistant.retrieval;

import com.javadocassistant.ingestion.model.Chunk;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.scoring.ScoringModel;
import dev.langchain4j.model.scoring.onnx.OnnxScoringModel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Reranker cross-encoder : le modèle lit la question et le passage ensemble (au lieu de comparer deux
 * vecteurs calculés séparément), ce qui juge mieux la pertinence, mais coûte un passage du modèle par
 * candidat. Le passage est précédé de son chemin « titre › chapitre › section », comme pour les embeddings.
 *
 * <p>Les scores sont les logits bruts du modèle (non bornés) : un seuil n'a de sens que pour ce modèle.
 */
public final class CrossEncoderReranker implements Reranker {

    static final String DOWNLOAD_HINT = """
            Téléchargez le modèle (cmd) :
              mkdir data\\models\\ms-marco-MiniLM-L-6-v2
              curl -L -o data\\models\\ms-marco-MiniLM-L-6-v2\\model.onnx https://huggingface.co/cross-encoder/ms-marco-MiniLM-L-6-v2/resolve/main/onnx/model.onnx
              curl -L -o data\\models\\ms-marco-MiniLM-L-6-v2\\tokenizer.json https://huggingface.co/cross-encoder/ms-marco-MiniLM-L-6-v2/resolve/main/tokenizer.json
            ou désactivez le reranker (set RETRIEVAL_RERANK=false).""";

    private final ScoringModel model;

    public CrossEncoderReranker(ScoringModel model) {
        this.model = Objects.requireNonNull(model, "model");
    }

    /** Charge le modèle ONNX ; refuse avec la commande de téléchargement si un fichier manque. */
    public static CrossEncoderReranker load(Path modelFile, Path tokenizerFile, int maxLength) {
        for (Path file : List.of(modelFile, tokenizerFile)) {
            if (!Files.isRegularFile(file)) {
                throw new IllegalStateException("Fichier du reranker introuvable : " + file.toAbsolutePath()
                        + System.lineSeparator() + DOWNLOAD_HINT);
            }
        }
        return new CrossEncoderReranker(new OnnxScoringModel(modelFile.toString(), tokenizerFile.toString(), maxLength));
    }

    @Override
    public double[] scores(String question, List<Candidate> candidates) {
        if (candidates.isEmpty()) {
            return new double[0];
        }
        var segments = candidates.stream().map(CrossEncoderReranker::textOf).toList();
        var scores = model.scoreAll(segments, question.strip()).content();
        if (scores.size() != candidates.size()) {
            throw new IllegalStateException("Le reranker a renvoyé " + scores.size() + " scores pour "
                    + candidates.size() + " passages");
        }
        return scores.stream().mapToDouble(Double::doubleValue).toArray();
    }

    private static TextSegment textOf(Candidate candidate) {
        var source = candidate.source();
        return TextSegment.from(Chunk.textForEmbedding(source.title(), source.chapter(), source.section(),
                candidate.text()));
    }
}
