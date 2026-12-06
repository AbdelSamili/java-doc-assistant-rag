package com.javadocassistant.config;

import org.springframework.boot.context.properties.ConfigurationPropertiesBinding;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/**
 * Lecture de {@code assistant.llm.provider} : sans tenir compte de la casse, et message clair avec les valeurs
 * possibles si la valeur est inconnue (au lieu de l'erreur de conversion générique de Spring).
 */
@Component
@ConfigurationPropertiesBinding
class LlmProviderConverter implements Converter<String, LlmProvider> {

    @Override
    public LlmProvider convert(String source) {
        return LlmProvider.parse(source);
    }
}
