package com.unitech.traceability.dto;

import jakarta.validation.constraints.NotNull;

public class CreateFinishedProductRequest {

    @NotNull(message = "Production order ID is required")
    private Long productionOrderId;

    private String idempotencyKey;

    public Long getProductionOrderId() { return productionOrderId; }
    public void setProductionOrderId(Long productionOrderId) { this.productionOrderId = productionOrderId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
}
