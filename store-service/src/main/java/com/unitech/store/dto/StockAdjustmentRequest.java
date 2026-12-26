package com.unitech.store.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class StockAdjustmentRequest {

    @NotBlank(message = "Component number is required")
    private String componentNumber;

    private String plantNumber;
    private String batchNumber;

    @NotNull(message = "Adjustment delta quantity is required")
    private BigDecimal deltaQuantity;

    @NotBlank(message = "Unit is required")
    private String unit;

    @NotBlank(message = "Adjustment reason is required")
    private String reason;

    public String getComponentNumber() { return componentNumber; }
    public void setComponentNumber(String componentNumber) { this.componentNumber = componentNumber; }
    public String getPlantNumber() { return plantNumber; }
    public void setPlantNumber(String plantNumber) { this.plantNumber = plantNumber; }
    public String getBatchNumber() { return batchNumber; }
    public void setBatchNumber(String batchNumber) { this.batchNumber = batchNumber; }
    public BigDecimal getDeltaQuantity() { return deltaQuantity; }
    public void setDeltaQuantity(BigDecimal deltaQuantity) { this.deltaQuantity = deltaQuantity; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
