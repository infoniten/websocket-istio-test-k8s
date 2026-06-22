package com.pivotService.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class CorsConfig {

    @Bean
    public WebMvcConfigurer webMvcConfigurer() {
        return new WebMvcConfigurer() {
            @Override
            public void addCorsMappings(CorsRegistry registry) {
                // Для Swagger
                registry.addMapping("/**")
                        .allowedOriginPatterns(
                                "https://sigma.sbrf.ru",
                                "https://simulation-ui.apps.asuat10.k8s.delta.sbrf.ru",
                                "http://localhost:5173"
                        )
                        .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS", "HEAD")
                        .allowedHeaders("*")
                        .exposedHeaders(
                                "Authorization",
                                "Content-Type",
                                "Content-Disposition",
                                "Allow-Control-Allow-Origin",
                                "Allow-Control-Allow-Credentials"
                        )
                        .allowCredentials(false)
                        .maxAge(3600);
            }
        };
    }
}
