package com.javadocassistant.api;

import com.javadocassistant.api.dto.AskRequest;
import com.javadocassistant.api.dto.AskResponse;
import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.service.AnswerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1")
@Tag(name = "Questions")
class AskController {

    private final AnswerService answers;
    private final int defaultPassages;

    AskController(AnswerService answers, AssistantProperties properties) {
        this.answers = answers;
        this.defaultPassages = properties.generation().passages();
    }

    @PostMapping("/ask")
    @Operation(summary = "Pose une question : réponse en cinq parties et sources citées",
            description = "Un refus (question hors des sources) est une réponse 200 de statut REFUSED, sans appel"
                    + " au LLM. Limité par adresse IP (429 au-delà).")
    @ApiResponse(responseCode = "200", description = "Réponse (ANSWERED, PARTIAL ou REFUSED)")
    AskResponse ask(@Valid @RequestBody AskRequest request) {
        return AskResponse.from(answers.ask(request.question(), request.passages(defaultPassages)));
    }
}
