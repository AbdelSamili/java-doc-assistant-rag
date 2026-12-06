package com.javadocassistant.api;

import com.javadocassistant.api.dto.HealthResponse;
import com.javadocassistant.service.SystemStatusService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1")
@Tag(name = "Système")
class HealthController {

    private final SystemStatusService status;

    HealthController(SystemStatusService status) {
        this.status = status;
    }

    @GetMapping("/health")
    @Operation(summary = "État : stockage, nombre de chunks, fournisseur LLM et modèle, reranker")
    HealthResponse health() {
        return HealthResponse.from(status.status());
    }
}
