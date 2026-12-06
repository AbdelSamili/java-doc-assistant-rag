package com.javadocassistant.api.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Limite les requêtes par adresse IP du client (adresse de la connexion : {@code X-Forwarded-For} n'est pas
 * cru, n'importe quel client pourrait le falsifier). Le dépassement est une exception, traduite en 429 par
 * {@code ApiExceptionHandler}.
 */
public final class RateLimitInterceptor implements HandlerInterceptor {

    private final SlidingWindowLimiter limiter;

    public RateLimitInterceptor(SlidingWindowLimiter limiter) {
        this.limiter = limiter;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (CorsUtils.isPreFlightRequest(request)) {
            return true; // la pré-vérification CORS du navigateur n'est pas une question
        }
        var decision = limiter.tryAcquire(request.getRemoteAddr());
        if (!decision.allowed()) {
            long seconds = Math.max(1, (decision.retryAfter().toMillis() + 999) / 1000);
            throw new RateLimitExceededException(seconds);
        }
        return true;
    }
}
