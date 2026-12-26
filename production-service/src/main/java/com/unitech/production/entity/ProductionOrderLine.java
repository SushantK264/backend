package com.unitech.production.entity;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "production_order_lines")
public class ProductionOrderLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "production_order_id", nullable = false)
    private ProductionOrder productionOrder;

    @Column(nullable = false)
    private Long bomItemId;

    @Column(nullable = false, length = 50)
    private String itemNumber;

    @Column(nullable = false, length = 100)
    private String componentNumber;

    @Column(nullable = false, length = 255)
    private String description;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal requiredQty;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal assignedQty = BigDecimal.ZERO;

    @Column(nullable = false, length = 30)
    private String unit;

    @Column(nullable = false, length = 120)
    private String qrCodeId;

    @Column(nullable = false)
    private boolean assigned = false;

    @Column(nullable = false)
    private boolean batchQr = false;

    private Long allocatedStationId;

    @Column(length = 100)
    private String allocatedStationName;

    private Long stationId;

    @Column(length = 100)
    private String stationName;

    @Column(length = 30)
    private String consumptionMethod; // QR_SCAN, MANUAL_ENTRY

    @Column(length = 100)
    private String scannedBy;

    private Instant scannedAt;

    public Long getId() { return id; }
    public ProductionOrder getProductionOrder() { return productionOrder; }
    public void setProductionOrder(ProductionOrder productionOrder) { this.productionOrder = productionOrder; }
    public Long getBomItemId() { return bomItemId; }
    public void setBomItemId(Long bomItemId) { this.bomItemId = bomItemId; }
    public String getItemNumber() { return itemNumber; }
    public void setItemNumber(String itemNumber) { this.itemNumber = itemNumber; }
    public String getComponentNumber() { return componentNumber; }
    public void setComponentNumber(String componentNumber) { this.componentNumber = componentNumber; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getRequiredQty() { return requiredQty; }
    public void setRequiredQty(BigDecimal requiredQty) { this.requiredQty = requiredQty; }
    public BigDecimal getAssignedQty() { return assignedQty; }
    public void setAssignedQty(BigDecimal assignedQty) { this.assignedQty = assignedQty; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public String getQrCodeId() { return qrCodeId; }
    public void setQrCodeId(String qrCodeId) { this.qrCodeId = qrCodeId; }
    public boolean isAssigned() { return assigned; }
    public void setAssigned(boolean assigned) { this.assigned = assigned; }
    public boolean isBatchQr() { return batchQr; }
    public void setBatchQr(boolean batchQr) { this.batchQr = batchQr; }
    public Long getAllocatedStationId() { return allocatedStationId; }
    public void setAllocatedStationId(Long allocatedStationId) { this.allocatedStationId = allocatedStationId; }
    public String getAllocatedStationName() { return allocatedStationName; }
    public void setAllocatedStationName(String allocatedStationName) { this.allocatedStationName = allocatedStationName; }
    public Long getStationId() { return stationId; }
    public void setStationId(Long stationId) { this.stationId = stationId; }
    public String getStationName() { return stationName; }
    public void setStationName(String stationName) { this.stationName = stationName; }
    public String getConsumptionMethod() { return consumptionMethod; }
    public void setConsumptionMethod(String consumptionMethod) { this.consumptionMethod = consumptionMethod; }
    public String getScannedBy() { return scannedBy; }
    public void setScannedBy(String scannedBy) { this.scannedBy = scannedBy; }
    public Instant getScannedAt() { return scannedAt; }
    public void setScannedAt(Instant scannedAt) { this.scannedAt = scannedAt; }
}
