package com.unitech.store.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;

public class IssueReversalRequest {

    @DecimalMin(value = "0.001", message = "Reversal quantity must be greater than zero")
    private BigDecimal quantity;

    @NotBlank(message = "Reversal reason is required")
    private String reason;

    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
