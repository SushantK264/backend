package com.unitech.apigateway.filter;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import reactor.core.publisher.Mono;

@Component
public class JwtAuthGatewayFilter implements GlobalFilter, Ordered {

    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/auth/login",
            "/api/auth/register",
            "/api/v1/auth/login",
            "/api/v1/auth/register",
            "/api/traceability/public",
            "/api/v1/traceability/public",
            "/actuator/health",
            "/actuator/info"
    );

    private final SecretKey secretKey;
    private final String expectedIssuer;

    public JwtAuthGatewayFilter(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.issuer:unitech-auth-service}") String expectedIssuer) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("APP_JWT_SECRET must be configured for API Gateway");
        }
        this.secretKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
        this.expectedIssuer = expectedIssuer;
    }

    @Override
    public int getOrder() {
        return -100;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();

        String correlationId = request.getHeaders().getFirst("X-Correlation-Id");
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = UUID.randomUUID().toString();
        }

        final String finalCorrelationId = correlationId;
        exchange.getResponse().getHeaders().set("X-Correlation-Id", finalCorrelationId);

        if (request.getMethod() == HttpMethod.OPTIONS || isPublicPath(path)) {
            ServerHttpRequest mutated = request.mutate()
                    .header("X-Correlation-Id", finalCorrelationId)
                    .build();
            return chain.filter(exchange.mutate().request(mutated).build());
        }

        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return unauthorized(exchange, path, "Missing or invalid Authorization header");
        }

        String token = authHeader.substring(7).trim();
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            if (claims.getSubject() == null || claims.getSubject().isBlank()) {
                return unauthorized(exchange, path, "JWT subject is missing");
            }
            if (claims.getExpiration() == null || claims.getExpiration().before(new Date())) {
                return unauthorized(exchange, path, "JWT token has expired");
            }
            if (expectedIssuer != null && !expectedIssuer.isBlank()
                    && claims.getIssuer() != null && !expectedIssuer.equals(claims.getIssuer())) {
                return unauthorized(exchange, path, "Invalid JWT issuer");
            }

            String role = claims.get("role", String.class);
            String department = claims.get("department", String.class);
            Object userIdObj = claims.get("userId");
            String userId = userIdObj != null ? String.valueOf(userIdObj) : "";

            ServerHttpRequest mutated = request.mutate()
                    .header("X-Correlation-Id", finalCorrelationId)
                    .header("X-Auth-User", claims.getSubject())
                    .header("X-Auth-Role", role != null ? role : "")
                    .header("X-Auth-Department", department != null ? department : "")
                    .header("X-Auth-User-Id", userId)
                    .build();

            return chain.filter(exchange.mutate().request(mutated).build());
        } catch (Exception ex) {
            return unauthorized(exchange, path, "Invalid or expired JWT token");
        }
    }

    private boolean isPublicPath(String path) {
        for (String publicPath : PUBLIC_PATHS) {
            if (path.equals(publicPath) || path.startsWith(publicPath + "/")) {
                return true;
            }
        }
        return false;
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String path, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = String.format(
                "{\"timestamp\":\"%s\",\"status\":401,\"code\":\"UNAUTHORIZED\",\"message\":\"%s\",\"path\":\"%s\"}",
                Instant.now().toString(),
                escapeJson(message),
                escapeJson(path)
        );
        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    private String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
