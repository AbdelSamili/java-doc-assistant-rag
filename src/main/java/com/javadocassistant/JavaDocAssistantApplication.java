package com.javadocassistant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class JavaDocAssistantApplication {

    public static void main(String[] args) {
        SpringApplication.run(JavaDocAssistantApplication.class, args);
    }
}
