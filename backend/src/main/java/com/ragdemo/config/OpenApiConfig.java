package com.ragdemo.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI ragDemoOpenApi() {
        return new OpenAPI().info(new Info()
                .title("RAG Document Q&A API")
                .description("Upload documents, then ask questions answered from their content via RAG.")
                .version("v0.1"));
    }
}
