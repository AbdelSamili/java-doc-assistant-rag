package com.javadocassistant;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.config.LlmProvider;
import com.javadocassistant.config.StoreKind;
import com.javadocassistant.generation.LlmClient;
import com.javadocassistant.generation.MockLlmClient;
import com.javadocassistant.retrieval.RetrievalPipeline;
import com.javadocassistant.service.AnswerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

/** Profil test : stockage en mémoire, démarre sans Docker (PGVector est le défaut de l'application). */
@SpringBootTest
@ActiveProfiles("test")
class ApplicationStartupTest {

    @Autowired
    private AssistantProperties properties;

    @Autowired
    private ApplicationContext context;

    @Test
    void testProfileUsesTheInMemoryStoreWithoutPgvectorCheck() {
        assertThat(properties.store()).isEqualTo(StoreKind.MEMORY);
        assertThat(context.containsBean("pgVectorStartupCheck")).isFalse();
    }

    @Test
    void retrievalPipelineIsBuiltFromTheDefaultConfiguration() {
        var pipeline = context.getBean(RetrievalPipeline.class);

        assertThat(properties.retrieval().hybrid().enabled()).isFalse();
        assertThat(properties.retrieval().rerank().enabled()).isFalse(); // désactivé par le profil test
        assertThat(pipeline.describe()).isEqualTo("vectorielle → max 2/section → MMR λ=0.70");
        assertThat(pipeline.describeRefusal()).isEqualTo("aucun refus");
    }

    @Test
    void contextStartsInMockMode() {
        assertThat(properties.llm().provider()).isEqualTo(LlmProvider.MOCK);
        assertThat(properties.gemini().model()).isNotBlank();
        assertThat(context.getBean(LlmClient.class)).isInstanceOf(MockLlmClient.class);
        assertThat(context.getBean(AnswerService.class)).isNotNull();
        assertThat(properties.generation().passages()).isEqualTo(5);
    }
}
