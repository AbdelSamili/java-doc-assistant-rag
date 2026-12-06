package com.javadocassistant;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.config.AssistantProperties.LlmProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "assistant.llm.provider=mock")
class ApplicationStartupTest {

    @Autowired
    private AssistantProperties properties;

    @Test
    void contextStartsInMockMode() {
        assertThat(properties.llm().provider()).isEqualTo(LlmProvider.MOCK);
        assertThat(properties.gemini().model()).isNotBlank();
    }
}
