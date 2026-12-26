package com.unitech.apigateway.config;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

@Configuration
public class GatewayConfig {

    @Value("${app.cors.allowed-origins:http://localhost:5173,http://localhost:3000}")
    private String allowedOrigins;

    @Bean
    public RouteLocator customRouteLocator(RouteLocatorBuilder builder) {
        return builder.routes()
                // AUTH-SERVICE routes (/api/v1/... rewritten to /api/... plus direct /api/...)
                .route("auth-service-v1", r -> r
                        .path("/api/v1/auth/**", "/api/v1/admin/**", "/api/v1/manager/**", "/api/v1/test/**")
                        .filters(f -> f.rewritePath("/api/v1/(?<segment>.*)", "/api/${segment}"))
                        .uri("lb://AUTH-SERVICE"))
                .route("auth-service", r -> r
                        .path("/api/auth/**", "/api/admin/**", "/api/manager/**", "/api/test/**")
                        .uri("lb://AUTH-SERVICE"))

                // MASTER-DATA-SERVICE routes
                .route("master-data-service-v1", r -> r
                        .path("/api/v1/products/**", "/api/v1/components/**", "/api/v1/suppliers/**",
                              "/api/v1/boms/**", "/api/v1/master-data/**", "/api/v1/station-configurations/**")
                        .filters(f -> f.rewritePath("/api/v1/(?<segment>.*)", "/api/${segment}"))
                        .uri("lb://MASTER-DATA-SERVICE"))
                .route("master-data-service", r -> r
                        .path("/api/products/**", "/api/components/**", "/api/suppliers/**",
                              "/api/boms/**", "/api/master-data/**", "/api/station-configurations/**")
                        .uri("lb://MASTER-DATA-SERVICE"))

                // STORE-SERVICE routes
                .route("store-service-v1", r -> r
                        .path("/api/v1/store/**")
                        .filters(f -> f.rewritePath("/api/v1/(?<segment>.*)", "/api/${segment}"))
                        .uri("lb://STORE-SERVICE"))
                .route("store-service", r -> r
                        .path("/api/store/**")
                        .uri("lb://STORE-SERVICE"))

                // PRODUCTION-SERVICE routes
                .route("production-service-v1", r -> r
                        .path("/api/v1/production/**")
                        .filters(f -> f.rewritePath("/api/v1/(?<segment>.*)", "/api/${segment}"))
                        .uri("lb://PRODUCTION-SERVICE"))
                .route("production-service", r -> r
                        .path("/api/production/**")
                        .uri("lb://PRODUCTION-SERVICE"))

                // QA-SERVICE routes
                .route("qa-service-v1", r -> r
                        .path("/api/v1/qa/**")
                        .filters(f -> f.rewritePath("/api/v1/(?<segment>.*)", "/api/${segment}"))
                        .uri("lb://QA-SERVICE"))
                .route("qa-service", r -> r
                        .path("/api/qa/**")
                        .uri("lb://QA-SERVICE"))

                // TRACEABILITY-SERVICE routes
                .route("traceability-service-v1", r -> r
                        .path("/api/v1/traceability/**")
                        .filters(f -> f.rewritePath("/api/v1/(?<segment>.*)", "/api/${segment}"))
                        .uri("lb://TRACEABILITY-SERVICE"))
                .route("traceability-service", r -> r
                        .path("/api/traceability/**")
                        .uri("lb://TRACEABILITY-SERVICE"))

                .build();
    }

    @Bean
    public CorsWebFilter corsWebFilter() {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("X-Correlation-Id", "Content-Disposition"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return new CorsWebFilter(source);
    }
}
