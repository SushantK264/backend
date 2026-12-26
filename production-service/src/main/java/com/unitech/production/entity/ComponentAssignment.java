package com.unitech.production.entity;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "component_assignments")
public class ComponentAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long productionOrderId;

    @Column(nullable = false, length = 80)
    private String orderNumber;

    @Column(nullable = false, length = 100)
    private String panelNumber;

    @Column(nullable = false)
    private Long bomItemRef;

    @Column(nullable = false, length = 50)
    private String itemNumber;

    @Column(nullable = false, length = 120)
    private String qrCodeId;

    @Column(nullable = false, length = 100)
    private String componentNumber;

    @Column(nullable = false, length = 255)
    private String componentDescription;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal assignedQty;

    @Column(nullable = false, length = 30)
    private String unit;

    @Column(length = 80)
    private String storeIssueRef;

    private Long stationId;

    @Column(length = 100)
    private String stationName;

    @Column(length = 30)
    private String consumptionMethod = "QR_SCAN";

    @Column(nullable = false, length = 100)
    private String scannedBy;

    @Column(nullable = false, updatable = false)
    private Instant scannedAt;

    @Column(nullable = false, length = 30)
    private String status = "ASSIGNED"; // ASSIGNED, REVERSED

    @Column(unique = true, length = 120)
    private String idempotencyKey;

    @PrePersist
    protected void onCreate() {
        if (scannedAt == null) {
            scannedAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public Long getProductionOrderId() { return productionOrderId; }
    public void setProductionOrderId(Long productionOrderId) { this.productionOrderId = productionOrderId; }
    public String getOrderNumber() { return orderNumber; }
    public void setOrderNumber(String orderNumber) { this.orderNumber = orderNumber; }
    public String getPanelNumber() { return panelNumber; }
    public void setPanelNumber(String panelNumber) { this.panelNumber = panelNumber; }
    public Long getBomItemRef() { return bomItemRef; }
    public void setBomItemRef(Long bomItemRef) { this.bomItemRef = bomItemRef; }
    public String getItemNumber() { return itemNumber; }
    public void setItemNumber(String itemNumber) { this.itemNumber = itemNumber; }
    public String getQrCodeId() { return qrCodeId; }
    public void setQrCodeId(String qrCodeId) { this.qrCodeId = qrCodeId; }
    public String getComponentNumber() { return componentNumber; }
    public void setComponentNumber(String componentNumber) { this.componentNumber = componentNumber; }
    public String getComponentDescription() { return componentDescription; }
    public void setComponentDescription(String componentDescription) { this.componentDescription = componentDescription; }
    public BigDecimal getAssignedQty() { return assignedQty; }
    public void setAssignedQty(BigDecimal assignedQty) { this.assignedQty = assignedQty; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public String getStoreIssueRef() { return storeIssueRef; }
    public void setStoreIssueRef(String storeIssueRef) { this.storeIssueRef = storeIssueRef; }
    public Long getStationId() { return stationId; }
    public void setStationId(Long stationId) { this.stationId = stationId; }
    public String getStationName() { return stationName; }
    public void setStationName(String stationName) { this.stationName = stationName; }
    public String getConsumptionMethod() { return consumptionMethod; }
    public void setConsumptionMethod(String consumptionMethod) { this.consumptionMethod = consumptionMethod; }
    public String getScannedBy() { return scannedBy; }
    public void setScannedBy(String scannedBy) { this.scannedBy = scannedBy; }
    public Instant getScannedAt() { return scannedAt; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
}
