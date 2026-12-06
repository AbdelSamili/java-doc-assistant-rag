package com.javadocassistant;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.config.AssistantProperties.LlmProvider;
import com.javadocassistant.config.StoreKind;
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
    void contextStartsInMockMode() {
        assertThat(properties.llm().provider()).isEqualTo(LlmProvider.MOCK);
        assertThat(properties.gemini().model()).isNotBlank();
    }
}
