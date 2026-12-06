package com.javadocassistant.api.error;

import com.javadocassistant.api.ratelimit.RateLimitExceededException;
import com.javadocassistant.generation.GenerationException;
import com.javadocassistant.generation.LlmQuotaException;
import com.javadocassistant.service.IndexNotAvailableException;
import com.javadocassistant.store.PgVectorUnavailableException;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.URI;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Toutes les erreurs de l'API au format ProblemDetail (RFC 9457, {@code application/problem+json}).
 * Les messages sont écrits ici : on ne renvoie jamais {@code getMessage()} d'une exception (le message d'un
 * fournisseur LLM ou de PostgreSQL pourrait contenir une adresse, un identifiant ou une clé), ni pile d'appels.
 * Le détail va dans les logs.
 */
@RestControllerAdvice
@ConditionalOnWebApplication
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    // --- 400 : requête invalide -------------------------------------------------------------------------

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var errors = new ArrayList<String>();
        ex.getBindingResult().getAllErrors().forEach(error -> errors.add(
                (error instanceof FieldError field ? field.getField() : error.getObjectName()) + " : "
                        + error.getDefaultMessage()));
        return validation(errors, headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var errors = new ArrayList<String>();
        ex.getParameterValidationResults().forEach(result -> {
            var name = result.getMethodParameter().getParameterName();
            result.getResolvableErrors().forEach(error -> errors.add(name + " : " + error.getDefaultMessage()));
        });
        return validation(errors, headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return validation(List.of("corps : JSON illisible ou de mauvais type"), headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(MissingServletRequestParameterException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return validation(List.of(ex.getParameterName() + " : paramètre obligatoire"), headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException ex, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        return validation(List.of(ex.getPropertyName() + " : valeur de mauvais type"), headers, request);
    }

    private ResponseEntity<Object> validation(List<String> errors, HttpHeaders headers, WebRequest request) {
        var problem = problem(HttpStatus.BAD_REQUEST, "validation", "Requête invalide",
                "La requête ne respecte pas les contraintes de l'API.");
        problem.setProperty("errors", errors);
        return handleExceptionInternal(new IllegalArgumentException("validation"), problem, headers,
                HttpStatus.BAD_REQUEST, request);
    }

    // --- 429 -------------------------------------------------------------------------------------------

    @ExceptionHandler(RateLimitExceededException.class)
    ResponseEntity<ProblemDetail> rateLimit(RateLimitExceededException e) {
        var problem = problem(HttpStatus.TOO_MANY_REQUESTS, "rate-limit", "Trop de requêtes",
                "Trop de questions depuis cette adresse : réessayer dans " + e.retryAfterSeconds() + " s.");
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(e.retryAfterSeconds())).body(problem);
    }

    @ExceptionHandler(LlmQuotaException.class)
    ResponseEntity<ProblemDetail> llmQuota(LlmQuotaException e) {
        log.warn("Quota du fournisseur LLM épuisé : {}", e.getMessage());
        var problem = problem(HttpStatus.TOO_MANY_REQUESTS, "llm-quota", "Quota du fournisseur épuisé",
                "Le quota du fournisseur de langage est épuisé : réessayer plus tard.");
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(problem);
    }

    // --- 502 / 504 : LLM -------------------------------------------------------------------------------

    @ExceptionHandler(GenerationException.class)
    ResponseEntity<ProblemDetail> generation(GenerationException e) {
        if (isTimeout(e)) {
            log.warn("Délai dépassé lors de l'appel au LLM : {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT).body(problem(HttpStatus.GATEWAY_TIMEOUT,
                    "timeout", "Délai dépassé", "Le fournisseur de langage n'a pas répondu à temps."));
        }
        log.warn("Erreur du LLM : {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(problem(HttpStatus.BAD_GATEWAY, "llm-error",
                "Erreur du fournisseur de langage",
                "Le fournisseur de langage a échoué ou renvoyé une réponse inutilisable : réessayer."));
    }

    // --- 503 : base vectorielle ou index ---------------------------------------------------------------

    @ExceptionHandler(PgVectorUnavailableException.class)
    ResponseEntity<ProblemDetail> vectorStore(PgVectorUnavailableException e) {
        return unavailableStore(e);
    }

    @ExceptionHandler(IndexNotAvailableException.class)
    ResponseEntity<ProblemDetail> index(IndexNotAvailableException e) {
        log.warn("Index indisponible : {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(problem(HttpStatus.SERVICE_UNAVAILABLE,
                "index-unavailable", "Index indisponible",
                "L'index du corpus est absent ou illisible : lancer l'ingestion."));
    }

    /** Filet : une erreur SQL ou de connexion dans la chaîne des causes = base injoignable (503), sinon 500. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception e) {
        if (causes(e).anyMatch(t -> t instanceof SQLException || t instanceof ConnectException)) {
            return unavailableStore(e);
        }
        log.error("Erreur inattendue", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(problem(HttpStatus.INTERNAL_SERVER_ERROR,
                "internal", "Erreur interne", "Une erreur interne est survenue."));
    }

    private ResponseEntity<ProblemDetail> unavailableStore(Exception e) {
        log.warn("Base vectorielle injoignable : {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(problem(HttpStatus.SERVICE_UNAVAILABLE,
                "vector-store-unavailable", "Base vectorielle injoignable",
                "La base vectorielle ne répond pas : vérifier que Docker et PostgreSQL sont lancés."));
    }

    // --- utilitaires -----------------------------------------------------------------------------------

    private static ProblemDetail problem(HttpStatus status, String type, String title, String detail) {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("urn:javadocassistant:problem:" + type));
        problem.setTitle(title);
        return problem;
    }

    private static boolean isTimeout(Throwable error) {
        return causes(error).anyMatch(t -> t instanceof TimeoutException || t instanceof InterruptedIOException
                || t.getClass().getSimpleName().contains("Timeout"));
    }

    private static java.util.stream.Stream<Throwable> causes(Throwable error) {
        var chain = new ArrayList<Throwable>();
        for (Throwable t = error; t != null && !chain.contains(t); t = t.getCause()) {
            chain.add(t);
        }
        return chain.stream();
    }
}
