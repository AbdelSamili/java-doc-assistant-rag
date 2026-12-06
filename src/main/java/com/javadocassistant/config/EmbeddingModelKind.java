package com.javadocassistant.config;

import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.embedding.onnx.allminilml6v2q.AllMiniLmL6V2QuantizedEmbeddingModel;
import dev.langchain4j.model.embedding.onnx.bgesmallenv15q.BgeSmallEnV15QuantizedEmbeddingModel;
import java.util.function.Supplier;

/**
 * Modèles d'embedding locaux (ONNX quantifié, exécutés dans la JVM).
 *
 * <p>{@code maxTokens} est la longueur de séquence du modèle : au-delà, le texte n'est plus représenté
 * comme pendant l'entraînement. {@code queryPrefix} est ajouté aux questions (pas aux passages),
 * comme le recommandent les auteurs de bge pour la recherche de passages.
 */
public enum EmbeddingModelKind {

    ALL_MINILM_L6_V2("all-MiniLM-L6-v2 (ONNX quantifié)", 384, 256, "",
            AllMiniLmL6V2QuantizedEmbeddingModel::new),
    BGE_SMALL_EN_V15("bge-small-en-v1.5 (ONNX quantifié)", 384, 512,
            "Represent this sentence for searching relevant passages: ",
            BgeSmallEnV15QuantizedEmbeddingModel::new);

    private final String displayName;
    private final int dimension;
    private final int maxTokens;
    private final String queryPrefix;
    private final Supplier<EmbeddingModel> factory;

    EmbeddingModelKind(String displayName, int dimension, int maxTokens, String queryPrefix,
            Supplier<EmbeddingModel> factory) {
        this.displayName = displayName;
        this.dimension = dimension;
        this.maxTokens = maxTokens;
        this.queryPrefix = queryPrefix;
        this.factory = factory;
    }

    /** Nom enregistré dans le manifeste : changer de modèle impose de reconstruire l'index. */
    public String displayName() {
        return displayName;
    }

    public int dimension() {
        return dimension;
    }

    public int maxTokens() {
        return maxTokens;
    }

    /** Texte réellement embarqué pour une question. */
    public String queryText(String question) {
        return queryPrefix + question;
    }

    /** Charge le modèle (et la bibliothèque native ONNX Runtime). */
    public EmbeddingModel create() {
        return factory.get();
    }
}
