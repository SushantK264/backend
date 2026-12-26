package com.unitech.store.client;

import java.math.BigDecimal;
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

import com.unitech.store.exception.ApiException;

import jakarta.servlet.http.HttpServletRequest;

@Component
public class StoreIntegrationClient {

    private final RestClient.Builder lbRestClientBuilder;

    public StoreIntegrationClient(@Qualifier("lbRestClientBuilder") RestClient.Builder lbRestClientBuilder) {
        this.lbRestClientBuilder = lbRestClientBuilder;
    }

    public ComponentInfo getActiveComponent(String componentNumber) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://MASTER-DATA-SERVICE").build();
            ComponentInfo comp = withAuthHeaders(client.get()
                    .uri("/api/components/number/{num}", componentNumber))
                    .retrieve()
                    .body(ComponentInfo.class);
            if (comp == null || !comp.active()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "Component is missing or inactive: " + componentNumber);
            }
            return comp;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                    "Component not found in Master Data: " + componentNumber);
        } catch (HttpClientErrorException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Master data validation failed for component: " + componentNumber);
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "MASTER-DATA-SERVICE is temporarily unavailable");
        }
    }

    public void validateActiveSupplier(String supplierCode) {
        if (supplierCode == null || supplierCode.isBlank()) {
            return;
        }
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://MASTER-DATA-SERVICE").build();
            SupplierInfo supplier = withAuthHeaders(client.get()
                    .uri("/api/suppliers/code/{code}", supplierCode))
                    .retrieve()
                    .body(SupplierInfo.class);
            if (supplier == null || !supplier.active()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "Supplier is inactive: " + supplierCode);
            }
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                    "Supplier not found in Master Data: " + supplierCode);
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "MASTER-DATA-SERVICE is temporarily unavailable");
        }
    }

    public ProductionOrderInfo getProductionOrder(Long orderId) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://PRODUCTION-SERVICE").build();
            ProductionOrderInfo order = withAuthHeaders(client.get()
                    .uri("/api/production/orders/{id}", orderId))
                    .retrieve()
                    .body(ProductionOrderInfo.class);
            if (order == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Production order not found: " + orderId);
            }
            return order;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                    "Production order not found: " + orderId);
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "PRODUCTION-SERVICE is temporarily unavailable");
        }
    }

    public BigDecimal getConsumedQtyForOrderComponent(Long orderId, String componentNumber) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://PRODUCTION-SERVICE").build();
            List<Map<String, Object>> assignments = withAuthHeaders(client.get()
                    .uri("/api/production/orders/{id}/components", orderId))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (assignments == null) {
                return BigDecimal.ZERO;
            }
            BigDecimal sum = BigDecimal.ZERO;
            for (Map<String, Object> row : assignments) {
                Object comp = row.get("componentNumber");
                Object status = row.get("status");
                Object qty = row.get("assignedQty");
                if (comp != null && componentNumber.equals(comp.toString())
                        && !"REVERSED".equals(String.valueOf(status)) && qty != null) {
                    sum = sum.add(new BigDecimal(qty.toString()));
                }
            }
            return sum;
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "PRODUCTION-SERVICE is temporarily unavailable to verify consumed quantities");
        }
    }

    public void notifyProductionStoreComplete(Long orderId, String requestNumber) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://PRODUCTION-SERVICE").build();
            withAuthHeaders(client.post().uri(uriBuilder -> uriBuilder
                    .path("/api/production/orders/{id}/store-complete")
                    .queryParam("requestNumber", requestNumber != null ? requestNumber : "")
                    .build(orderId)))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "Failed to notify PRODUCTION-SERVICE of store material completion");
        }
    }

    public void emitAuditEvent(
            String action,
            String previousStatus,
            String newStatus,
            String requestNumber,
            String panelNumber,
            String details) {
        try {
            var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            String userId = auth != null ? auth.getName() : "SYSTEM";
            String role = "USER";
            String dept = "STORE";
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
            body.put("panelNumber", panelNumber);
            body.put("details", details);

            RestClient client = lbRestClientBuilder.baseUrl("http://TRACEABILITY-SERVICE").build();
            withAuthHeaders(client.post().uri("/api/traceability/audit-logs").body(body))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ignored) {
            // Best-effort centralized audit log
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

    public record ComponentInfo(Long id, String componentNumber, String description, String unit, boolean active) {}
    public record SupplierInfo(Long id, String supplierCode, String supplierName, boolean active) {}
    public record OrderLineInfo(
            Long id,
            Long bomItemId,
            String itemNumber,
            String componentNumber,
            String description,
            BigDecimal requiredQty,
            BigDecimal assignedQty,
            String unit,
            String qrCodeId,
            boolean batchQr) {
        public OrderLineInfo(
                Long id,
                String itemNumber,
                String componentNumber,
                String description,
                BigDecimal requiredQty,
                BigDecimal assignedQty,
                String unit) {
            this(id, null, itemNumber, componentNumber, description, requiredQty, assignedQty, unit, null, false);
        }
    }
    public record ProductionOrderInfo(
            Long id,
            String orderNumber,
            String productNumber,
            String panelNumber,
            String plantNumber,
            Long bomId,
            String bomNumber,
            String bomRevision,
            String status,
            List<OrderLineInfo> lines) {
        public ProductionOrderInfo(
                Long id,
                String orderNumber,
                String productNumber,
                String panelNumber,
                String plantNumber,
                String bomNumber,
                String status,
                List<OrderLineInfo> lines) {
            this(id, orderNumber, productNumber, panelNumber, plantNumber, null, bomNumber, null, status, lines);
        }
    }
}
