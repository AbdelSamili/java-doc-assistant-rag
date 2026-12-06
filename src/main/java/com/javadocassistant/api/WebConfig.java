package com.javadocassistant.api;

import com.javadocassistant.api.ratelimit.RateLimitInterceptor;
import com.javadocassistant.api.ratelimit.SlidingWindowLimiter;
import com.javadocassistant.config.AssistantProperties;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** CORS pour l'interface React et limite de requêtes sur {@code POST /api/v1/ask}. */
@Configuration
@ConditionalOnWebApplication
public class WebConfig implements WebMvcConfigurer {

    public static final String ASK_PATH = "/api/v1/ask";

    private final AssistantProperties.Api settings;

    WebConfig(AssistantProperties properties) {
        this.settings = properties.api();
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(settings.corsAllowedOrigins().toArray(String[]::new))
                .allowedMethods("GET", "POST", "OPTIONS")
                .allowedHeaders("Content-Type", "Accept")
                .exposedHeaders("Retry-After")
                .maxAge(3600);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        var limit = settings.rateLimit();
        if (limit.enabled()) {
            var limiter = new SlidingWindowLimiter(limit.maxRequests(), limit.window(), Clock.systemUTC());
            registry.addInterceptor(new RateLimitInterceptor(limiter)).addPathPatterns(ASK_PATH);
        }
    }
}
