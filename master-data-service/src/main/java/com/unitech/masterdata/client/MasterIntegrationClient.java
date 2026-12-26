package com.unitech.masterdata.client;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.unitech.masterdata.exception.ApiException;

import jakarta.servlet.http.HttpServletRequest;

@Component
public class MasterIntegrationClient {

    private final RestClient.Builder lbRestClientBuilder;

    public MasterIntegrationClient(@Qualifier("lbRestClientBuilder") RestClient.Builder lbRestClientBuilder) {
        this.lbRestClientBuilder = lbRestClientBuilder;
    }

    public boolean hasOrdersForBom(Long bomId) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://PRODUCTION-SERVICE").build();
            List<Map<String, Object>> orders = withAuthHeaders(client.get()
                    .uri("/api/production/orders/bom/{bomId}", bomId))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            return orders != null && !orders.isEmpty();
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "PRODUCTION-SERVICE is temporarily unavailable to verify BOM usage.");
        }
    }

    public boolean hasSubmittedOrdersForBom(Long bomId) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://PRODUCTION-SERVICE").build();
            List<Map<String, Object>> orders = withAuthHeaders(client.get()
                    .uri("/api/production/orders/bom/{bomId}", bomId))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (orders == null || orders.isEmpty()) return false;
            return orders.stream().anyMatch(o -> {
                String st = o.get("status") != null ? String.valueOf(o.get("status")).toUpperCase() : "";
                return !"BOM_UPLOADED".equals(st) && !"DRAFT".equals(st);
            });
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "PRODUCTION-SERVICE is temporarily unavailable to verify BOM usage.");
        }
    }

    public void assertNoActiveProductionLock() {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://PRODUCTION-SERVICE").build();
            Map<String, Object> lock = withAuthHeaders(client.get()
                    .uri("/api/production/orders/active-lock"))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (lock != null && Boolean.TRUE.equals(lock.get("locked"))) {
                String msg = lock.get("message") != null
                        ? String.valueOf(lock.get("message"))
                        : "Another Production/Store request is currently active. Complete it first.";
                throw new ApiException(HttpStatus.CONFLICT, "STORE_BUSY", msg);
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "PRODUCTION-SERVICE is temporarily unavailable to verify active request status.");
        }
    }

    public void emitAuditEvent(
            String action,
            String previousStatus,
            String newStatus,
            String requestNumber,
            String productSerialNumber,
            String panelNumber,
            String details) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            String userId = auth != null ? auth.getName() : "SYSTEM";
            String role = extractAuthority(auth, "ROLE_", "USER");
            String dept = extractAuthority(auth, "DEPT_", "PRODUCTION");

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("userId", userId);
            body.put("userRole", role);
            body.put("department", dept);
            body.put("action", action);
            body.put("previousStatus", previousStatus);
            body.put("newStatus", newStatus);
            body.put("requestNumber", requestNumber);
            body.put("productSerialNumber", productSerialNumber);
            body.put("panelNumber", panelNumber);
            body.put("details", details);

            RestClient client = lbRestClientBuilder.baseUrl("http://TRACEABILITY-SERVICE").build();
            withAuthHeaders(client.post()
                    .uri("/api/traceability/audit-logs")
                    .body(body))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ignored) {
            // Non-blocking enterprise audit dispatch; local MasterAuditLog remains intact
        }
    }

    private String extractAuthority(Authentication auth, String prefix, String fallback) {
        if (auth == null || auth.getAuthorities() == null) return fallback;
        for (GrantedAuthority ga : auth.getAuthorities()) {
            String a = ga.getAuthority();
            if (a != null && a.startsWith(prefix)) {
                return a.substring(prefix.length());
            }
        }
        return fallback;
    }

    private RestClient.RequestHeadersSpec<?> withAuthHeaders(RestClient.RequestHeadersSpec<?> spec) {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            HttpServletRequest req = attrs.getRequest();
            String auth = req.getHeader(HttpHeaders.AUTHORIZATION);
            String corrId = req.getHeader("X-Correlation-Id");
            if (auth != null && !auth.isBlank()) {
                spec = spec.header(HttpHeaders.AUTHORIZATION, auth);
            }
            if (corrId != null && !corrId.isBlank()) {
                spec = spec.header("X-Correlation-Id", corrId);
            }
        }
        return spec;
    }
}
