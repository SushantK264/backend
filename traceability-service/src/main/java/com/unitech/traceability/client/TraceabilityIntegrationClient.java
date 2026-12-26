package com.unitech.traceability.client;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.unitech.traceability.exception.ApiException;

import jakarta.servlet.http.HttpServletRequest;

@Component
public class TraceabilityIntegrationClient {

    private final RestClient.Builder lbRestClientBuilder;

    public TraceabilityIntegrationClient(@Qualifier("lbRestClientBuilder") RestClient.Builder lbRestClientBuilder) {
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

    public List<ComponentAssignmentInfo> getOrderComponents(Long orderId) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://PRODUCTION-SERVICE").build();
            List<ComponentAssignmentInfo> list = withAuthHeaders(
                    client.get().uri("/api/production/orders/{id}/components", orderId))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            return list != null ? list : List.of();
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "PRODUCTION-SERVICE is temporarily unavailable");
        }
    }

    public List<ProductionEventInfo> getOrderEvents(Long orderId) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://PRODUCTION-SERVICE").build();
            List<ProductionEventInfo> list = withAuthHeaders(
                    client.get().uri("/api/production/orders/{id}/events", orderId))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            return list != null ? list : List.of();
        } catch (RestClientException ex) {
            return List.of();
        }
    }

    public List<QaInspectionInfo> getOrderInspections(Long orderId) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://QA-SERVICE").build();
            List<QaInspectionInfo> list = withAuthHeaders(
                    client.get().uri("/api/qa/orders/{id}/inspections", orderId))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            return list != null ? list : List.of();
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "QA-SERVICE is temporarily unavailable");
        }
    }

    public List<Map<String, Object>> getOrderStoreIssues(Long orderId) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://STORE-SERVICE").build();
            Map<String, Object> body = withAuthHeaders(
                    client.get().uri("/api/store/issues/order/{id}", orderId))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (body != null && body.get("issues") instanceof List<?> rawList) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> cast = (List<Map<String, Object>>) rawList;
                return cast;
            }
            return List.of();
        } catch (RestClientException ex) {
            return List.of();
        }
    }

    public void markOrderReleasedToFinal(Long orderId, String productUid) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://PRODUCTION-SERVICE").build();
            withAuthHeaders(client.patch().uri(uriBuilder -> uriBuilder
                    .path("/api/production/orders/{id}/qa-status")
                    .queryParam("status", "RELEASED_TO_FINAL")
                    .queryParam("remarks", "Finished Product " + productUid + " released")
                    .build(orderId)))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "Failed to update production order final release status");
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
            Long id, Long bomItemId, String itemNumber, String componentNumber,
            String description, BigDecimal requiredQty, BigDecimal assignedQty,
            String unit, String qrCodeId, boolean assigned, String stationName) {
        public OrderLineInfo(
                Long id, Long bomItemId, String itemNumber, String componentNumber,
                String description, BigDecimal requiredQty, BigDecimal assignedQty,
                String unit, String qrCodeId, boolean assigned) {
            this(id, bomItemId, itemNumber, componentNumber, description, requiredQty,
                    assignedQty, unit, qrCodeId, assigned, null);
        }
    }

    public record ProductionOrderInfo(
            Long id, String orderNumber, String productNumber, String panelNumber,
            String plantNumber, Long bomId, String bomNumber, String bomRevision,
            String status, String assignedOperator, Instant startedAt,
            Instant completedAt, String completedBy,
            String storeRequestNumber, String storeCompletedBy, Instant storeCompletedAt,
            List<OrderLineInfo> lines) {
        public ProductionOrderInfo(
                Long id, String orderNumber, String productNumber, String panelNumber,
                String plantNumber, Long bomId, String bomNumber, String bomRevision,
                String status, String assignedOperator, Instant startedAt,
                Instant completedAt, String completedBy, List<OrderLineInfo> lines) {
            this(id, orderNumber, productNumber, panelNumber, plantNumber, bomId, bomNumber,
                    bomRevision, status, assignedOperator, startedAt, completedAt, completedBy,
                    null, null, null, lines);
        }
    }

    public record ComponentAssignmentInfo(
            Long id, Long productionOrderId, Long bomItemRef, String itemNumber,
            String qrCodeId, String componentNumber, String componentDescription,
            BigDecimal assignedQty, String unit, String storeIssueRef,
            String stationName, String consumptionMethod, String scannedBy, Instant scannedAt, String status) {
        public ComponentAssignmentInfo(
                Long id, Long productionOrderId, Long bomItemRef, String itemNumber,
                String qrCodeId, String componentNumber, String componentDescription,
                BigDecimal assignedQty, String unit, String storeIssueRef,
                String scannedBy, Instant scannedAt, String status) {
            this(id, productionOrderId, bomItemRef, itemNumber, qrCodeId, componentNumber,
                    componentDescription, assignedQty, unit, storeIssueRef, null, "QR_SCAN", scannedBy, scannedAt, status);
        }
    }

    public record ProductionEventInfo(
            Long id, Long orderId, String eventType, String actorId,
            Instant eventTime, String remarks) {}

    public record QaInspectionInfo(
            Long id, String inspectionNumber, Long productionOrderId,
            Integer attemptNumber, String result, String status, String disposition,
            String inspectorId, Instant inspectedAt, String remarks) {}
}
