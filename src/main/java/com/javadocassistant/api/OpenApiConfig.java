package com.javadocassistant.api;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Titre et description de la documentation OpenAPI (Swagger UI : /swagger-ui.html). */
@Configuration
@ConditionalOnWebApplication
class OpenApiConfig {

    @Bean
    OpenAPI javaDocAssistantApi() {
        return new OpenAPI().info(new Info()
                .title("JavaDocAssistant API")
                .version("v1")
                .description("Assistant RAG sur Java : réponses en cinq parties (concept, bonne pratique, exemple de"
                        + " code, erreurs à éviter, sources citées) à partir de livres et de documentation."
                        + " Les livres ne sont jamais renvoyés en entier : un extrait de 250 caractères au plus."));
    }
}
