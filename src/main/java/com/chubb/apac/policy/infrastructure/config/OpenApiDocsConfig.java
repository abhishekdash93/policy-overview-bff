package com.chubb.apac.policy.infrastructure.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Serves the hand-written OpenAPI contract ({@code classpath:/openapi/}) at {@code /openapi/**},
 * so Swagger UI shows the static spec (the source of truth) rather than one derived from code.
 */
@Configuration
public class OpenApiDocsConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/openapi/**").addResourceLocations("classpath:/openapi/");
    }
}
