package com.javadocassistant.store;

import java.util.Objects;

/** PGVector n'est pas utilisable : base injoignable, mot de passe absent ou refusé, base inexistante. */
public class PgVectorUnavailableException extends RuntimeException {

    /** Cause de l'échec, pour proposer la bonne action. */
    public enum Reason {
        /** Rien n'écoute à l'adresse configurée : conteneur arrêté ou Docker non lancé. */
        UNREACHABLE,
        /** POSTGRES_PASSWORD n'est défini ni dans .env ni dans la session. */
        MISSING_PASSWORD,
        /** Utilisateur ou mot de passe refusé. */
        AUTHENTICATION_FAILED,
        /** La base nommée n'existe pas sur le serveur. */
        DATABASE_MISSING,
        /** Autre erreur SQL à la connexion. */
        OTHER
    }

    private final Reason reason;
    private final String target;

    /** @param target adresse visée, sans mot de passe ({@code user@host:port/base}) */
    public PgVectorUnavailableException(Reason reason, String target, String detail, Throwable cause) {
        super("PGVector indisponible (" + reason + ", " + target + ") : " + detail, cause);
        this.reason = Objects.requireNonNull(reason, "reason");
        this.target = Objects.requireNonNull(target, "target");
    }

    public Reason reason() {
        return reason;
    }

    public String target() {
        return target;
    }
}
