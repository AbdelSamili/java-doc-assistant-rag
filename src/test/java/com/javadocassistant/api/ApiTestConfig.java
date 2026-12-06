package com.javadocassistant.api;

import com.javadocassistant.api.error.ApiExceptionHandler;
import com.javadocassistant.config.AssistantProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;

/** Ce que les tranches {@code @WebMvcTest} ne chargent pas : propriétés {@code assistant.*}, CORS, erreurs. */
@TestConfiguration
@EnableConfigurationProperties(AssistantProperties.class)
@Import({WebConfig.class, ApiExceptionHandler.class})
class ApiTestConfig {
}
