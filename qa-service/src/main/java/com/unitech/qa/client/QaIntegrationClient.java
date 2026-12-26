package com.unitech.qa.client;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.unitech.qa.exception.ApiException;

import jakarta.servlet.http.HttpServletRequest;

@Component
public class QaIntegrationClient {

    private final RestClient.Builder lbRestClientBuilder;

    public QaIntegrationClient(@Qualifier("lbRestClientBuilder") RestClient.Builder lbRestClientBuilder) {
        this.lbRestClientBuilder = lbRestClientBuilder;
    }

    public ProductionOrderInfo getOrder(Long orderId) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://PRODUCTION-SERVICE").build();
            ProductionOrderInfo info = withAuthHeaders(client.get().uri("/api/production/orders/{id}", orderId))
                    .retrieve()
                    .body(ProductionOrderInfo.class);
            if (info == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Production order not found: " + orderId);
            }
            return info;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                    "Production order not found: " + orderId);
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "PRODUCTION-SERVICE is temporarily unavailable");
        }
    }

    public void updateOrderQaStatus(Long orderId, String status, String remarks) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://PRODUCTION-SERVICE").build();
            withAuthHeaders(client.patch().uri(uriBuilder -> uriBuilder
                    .path("/api/production/orders/{id}/qa-status")
                    .queryParam("status", status)
                    .queryParam("remarks", remarks != null ? remarks : "")
                    .build(orderId)))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "Failed to sync QA status to PRODUCTION-SERVICE");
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
            var auth = SecurityContextHolder.getContext().getAuthentication();
            String userId = auth != null ? auth.getName() : "SYSTEM";
            String role = "USER";
            String dept = "QUALITY";
            if (auth != null && auth.getAuthorities() != null) {
                for (var ga : auth.getAuthorities()) {
                    String a = ga.getAuthority();
                    if (a != null && a.startsWith("ROLE_")) role = a.substring(5);
                    if (a != null && a.startsWith("DEPT_")) dept = a.substring(5);
                }
            }
            Map<String, Object> body = new java.util.LinkedHashMap<>();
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
            withAuthHeaders(client.post().uri("/api/traceability/audit-logs").body(body))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ignored) {
            // Best-effort audit dispatch
        }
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

    public record OrderLineInfo(
            Long id,
            Long bomItemId,
            String itemNumber,
            String componentNumber,
            String description,
            BigDecimal requiredQty,
            String unit,
            String qrCodeId,
            boolean assigned,
            String stationName,
            String scannedBy,
            Instant scannedAt) {}

    public record ProductionOrderInfo(
            Long id,
            String orderNumber,
            String productNumber,
            String panelNumber,
            String plantNumber,
            String bomNumber,
            String status,
            List<OrderLineInfo> lines) {
        public ProductionOrderInfo(
                Long id,
                String orderNumber,
                String productNumber,
                String panelNumber,
                String plantNumber,
                String bomNumber,
                String status) {
            this(id, orderNumber, productNumber, panelNumber, plantNumber, bomNumber, status, List.of());
        }
    }
}
