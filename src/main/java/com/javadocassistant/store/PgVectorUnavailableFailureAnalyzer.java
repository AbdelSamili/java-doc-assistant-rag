package com.javadocassistant.store;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/**
 * Remplace la longue pile d'erreurs d'un démarrage sans PGVector par un rapport court : ce qui manque et la
 * commande à lancer. Déclaré dans {@code META-INF/spring.factories}.
 */
class PgVectorUnavailableFailureAnalyzer extends AbstractFailureAnalyzer<PgVectorUnavailableException> {

    private static final String MEMORY_ALTERNATIVE = """
            Sans Docker, utilisez l'index JSON en mémoire :
                set ASSISTANT_STORE=memory""";

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, PgVectorUnavailableException cause) {
        var description = switch (cause.reason()) {
            case UNREACHABLE -> "La base PGVector (" + cause.target() + ") est injoignable :"
                    + " le conteneur n'est pas lancé, ou Docker Desktop est arrêté.";
            case MISSING_PASSWORD -> "Le mot de passe PGVector (POSTGRES_PASSWORD) n'est pas défini.";
            case AUTHENTICATION_FAILED -> "PGVector refuse la connexion de " + cause.target()
                    + " : utilisateur ou mot de passe incorrect.";
            case DATABASE_MISSING -> "La base de " + cause.target() + " n'existe pas sur le serveur PGVector.";
            case OTHER -> "Connexion à PGVector (" + cause.target() + ") impossible : " + rootCause(cause);
        };
        var action = switch (cause.reason()) {
            case UNREACHABLE, OTHER -> """
                    Lancez Docker Desktop, puis la base, depuis le dossier du projet :
                        docker compose up -d
                    et relancez l'application une fois le service « healthy » (docker compose ps).
                    """ + MEMORY_ALTERNATIVE;
            case MISSING_PASSWORD -> """
                    Créez le fichier .env à partir du modèle et choisissez un mot de passe :
                        copy .env.example .env
                    puis : docker compose up -d
                    """ + MEMORY_ALTERNATIVE;
            case AUTHENTICATION_FAILED, DATABASE_MISSING -> """
                    Vérifiez POSTGRES_USER, POSTGRES_PASSWORD et POSTGRES_DB dans .env : ils doivent être ceux
                    avec lesquels le volume a été créé. Pour repartir de zéro (efface la base) :
                        docker compose down -v
                        docker compose up -d
                    """ + MEMORY_ALTERNATIVE;
        };
        return new FailureAnalysis(description, action, cause);
    }

    private static String rootCause(Throwable failure) {
        var root = failure;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getMessage();
    }
}
