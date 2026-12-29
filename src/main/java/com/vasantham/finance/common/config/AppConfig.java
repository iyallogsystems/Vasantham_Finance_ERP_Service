package com.vasantham.finance.common.config;

import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Clock;

@Configuration
@ConfigurationPropertiesScan("com.vasantham.finance")
public class AppConfig implements WebMvcConfigurer {

    private final FinanceProperties properties;

    public AppConfig(FinanceProperties properties) {
        this.properties = properties;
    }

    /** Use this for "today", so dates follow the business time zone and tests can control it. */
    @Bean
    Clock clock() {
        return Clock.system(properties.timeZone());
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns(properties.cors().allowedOrigins().toArray(String[]::new))
                .allowedMethods("GET", "POST", "PUT");
    }
}
