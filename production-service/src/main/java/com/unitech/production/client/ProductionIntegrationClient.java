package com.unitech.production.client;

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

import com.unitech.production.exception.ApiException;

import jakarta.servlet.http.HttpServletRequest;
import tools.jackson.databind.ObjectMapper;

@Component
public class ProductionIntegrationClient {

    private final RestClient.Builder lbRestClientBuilder;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ProductionIntegrationClient(@Qualifier("lbRestClientBuilder") RestClient.Builder lbRestClientBuilder) {
        this.lbRestClientBuilder = lbRestClientBuilder;
    }

    public BomInfo configureBomQrModes(Long bomId, Object payload) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://MASTER-DATA-SERVICE").build();
            return withAuthHeaders(client.put()
                    .uri("/api/boms/{id}/qr-modes", bomId)
                    .body(payload))
                    .retrieve()
                    .body(BomInfo.class);
        } catch (HttpClientErrorException ex) {
            throw extractStoreError(ex, "Failed to update BOM QR mode");
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "MASTER-DATA-SERVICE is temporarily unavailable");
        }
    }

    public void deleteBomBestEffort(Long bomId) {
        if (bomId == null) return;
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://MASTER-DATA-SERVICE").build();
            withAuthHeaders(client.delete().uri("/api/boms/{id}", bomId))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ignored) {
            // Safe best-effort cleanup when discarding an unstarted draft BOM
        }
    }

    public BomInfo getBomByIdOrNumber(Long bomId, String bomNumber) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://MASTER-DATA-SERVICE").build();
            if (bomId != null) {
                return withAuthHeaders(client.get().uri("/api/boms/{id}", bomId))
                        .retrieve()
                        .body(BomInfo.class);
            }
            return withAuthHeaders(client.get().uri("/api/boms/number/{num}", bomNumber))
                    .retrieve()
                    .body(BomInfo.class);
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "BOM not found in Master Data");
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "MASTER-DATA-SERVICE is temporarily unavailable");
        }
    }

    public QrLookupInfo lookupQrCode(String qrCodeId) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://MASTER-DATA-SERVICE").build();
            return withAuthHeaders(client.get().uri("/api/boms/items/qr/{qr}", qrCodeId))
                    .retrieve()
                    .body(QrLookupInfo.class);
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ApiException(HttpStatus.NOT_FOUND, "QR_NOT_FOUND",
                    "Component QR code not recognised: " + qrCodeId);
        } catch (HttpClientErrorException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Failed to resolve QR code: " + qrCodeId);
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "MASTER-DATA-SERVICE is temporarily unavailable");
        }
    }

    @SuppressWarnings("unchecked")
    public StoreOrderIssueSummary getOrderIssues(Long orderId) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://STORE-SERVICE").build();
            Map<String, Object> body = withAuthHeaders(client.get().uri("/api/store/issues/order/{id}", orderId))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (body == null) {
                return new StoreOrderIssueSummary(Map.of(), Map.of());
            }
            Map<String, BigDecimal> netByComp = new java.util.LinkedHashMap<>();
            Object rawNet = body.get("netIssuedByComponent");
            if (rawNet instanceof Map<?, ?> m) {
                m.forEach((k, v) -> netByComp.put(String.valueOf(k), new BigDecimal(String.valueOf(v))));
            }
            Map<String, String> refByComp = new java.util.LinkedHashMap<>();
            Object rawRef = body.get("latestIssueRefByComponent");
            if (rawRef instanceof Map<?, ?> m) {
                m.forEach((k, v) -> refByComp.put(String.valueOf(k), String.valueOf(v)));
            }
            return new StoreOrderIssueSummary(netByComp, refByComp);
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "STORE-SERVICE is temporarily unavailable");
        }
    }

    public List<Map<String, Object>> getStationComponentRules(String productOrPanelNumber) {
        if (productOrPanelNumber == null || productOrPanelNumber.isBlank()) {
            return List.of();
        }
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://MASTER-DATA-SERVICE").build();
            List<Map<String, Object>> list = withAuthHeaders(client.get()
                    .uri("/api/products/{num}/station-configurations", productOrPanelNumber.trim()))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            return list != null ? list : List.of();
        } catch (Exception ex) {
            return List.of();
        }
    }

    public void updateStoreRequestByOrder(Long orderId, String panelNumber, String bomRevision, String remarks) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://STORE-SERVICE").build();
            Map<String, String> payload = new java.util.LinkedHashMap<>();
            if (panelNumber != null) payload.put("panelNumber", panelNumber);
            if (bomRevision != null) payload.put("bomRevision", bomRevision);
            if (remarks != null) payload.put("remarks", remarks);
            withAuthHeaders(client.put()
                    .uri("/api/store/requests/by-order/{orderId}", orderId)
                    .body(payload))
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.NotFound ex) {
            // Order does not have a StoreMaterialRequest (e.g. direct RELEASED order)
        } catch (HttpClientErrorException ex) {
            throw extractStoreError(ex, "Store update rejected");
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "STORE-SERVICE is temporarily unavailable");
        }
    }

    public void deleteStoreRequestByOrder(Long orderId) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://STORE-SERVICE").build();
            withAuthHeaders(client.delete()
                    .uri("/api/store/requests/by-order/{orderId}", orderId))
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.NotFound ex) {
            // Order has no store request; safe to proceed
        } catch (HttpClientErrorException ex) {
            throw extractStoreError(ex, "Store delete rejected");
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "STORE-SERVICE is temporarily unavailable");
        }
    }

    public Map<String, Object> createStoreRequest(Long orderId, String remarks) {
        try {
            RestClient client = lbRestClientBuilder.baseUrl("http://STORE-SERVICE").build();
            Map<String, Object> payload = new java.util.LinkedHashMap<>();
            payload.put("productionOrderId", orderId);
            if (remarks != null) payload.put("remarks", remarks);
            return withAuthHeaders(client.post()
                    .uri("/api/store/requests")
                    .body(payload))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
        } catch (HttpClientErrorException ex) {
            throw extractStoreError(ex, "Failed to create Store Material Request");
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "STORE-SERVICE is temporarily unavailable");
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
            var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            String userId = auth != null ? auth.getName() : "SYSTEM";
            String role = "USER";
            String dept = "PRODUCTION";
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
            // Best-effort enterprise audit dispatch
        }
    }

    @SuppressWarnings("unchecked")
    private ApiException extractStoreError(HttpClientErrorException ex, String fallback) {
        String code = ex.getStatusCode().value() == 409 ? "STORE_IN_PROGRESS" : "VALIDATION_ERROR";
        String msg = fallback;
        try {
            Map<String, Object> parsed = objectMapper.readValue(ex.getResponseBodyAsString(), Map.class);
            if (parsed.get("code") != null) code = String.valueOf(parsed.get("code"));
            if (parsed.get("message") != null) msg = String.valueOf(parsed.get("message"));
        } catch (Exception ignored) {
            if (!ex.getResponseBodyAsString().isBlank()) msg = ex.getResponseBodyAsString();
        }
        return new ApiException(
                HttpStatus.valueOf(ex.getStatusCode().value()),
                code,
                msg);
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

    public record BomItemInfo(
            Long id,
            String itemNumber,
            String componentNumber,
            String description,
            BigDecimal quantity,
            String unit,
            String qrCodeId,
            boolean batchQr) {
        public BomItemInfo(
                Long id,
                String itemNumber,
                String componentNumber,
                String description,
                BigDecimal quantity,
                String unit,
                String qrCodeId) {
            this(id, itemNumber, componentNumber, description, quantity, unit, qrCodeId, false);
        }
    }

    public record BomInfo(
            Long id,
            String bomNumber,
            String panelNumber,
            String plantNumber,
            String productNumber,
            String description,
            String revision,
            String status,
            List<BomItemInfo> items) {}

    public record QrLookupInfo(
            Long id,
            Long bomId,
            String bomNumber,
            String panelNumber,
            String plantNumber,
            String productNumber,
            String bomRevision,
            String bomStatus,
            String itemNumber,
            String componentNumber,
            String description,
            BigDecimal quantity,
            String unit,
            String qrCodeId) {}

    public record StoreOrderIssueSummary(
            Map<String, BigDecimal> netIssuedByComponent,
            Map<String, String> latestIssueRefByComponent) {}
}
