package com.unitech.store.entity;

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
@Table(name = "material_issues")
public class MaterialIssue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 60)
    private String issueNumber;

    @Column(nullable = false)
    private Long productionOrderId;

    @Column(nullable = false, length = 100)
    private String productionOrderNumber;

    @Column(nullable = false, length = 100)
    private String componentNumber;

    @Column(nullable = false, length = 50)
    private String plantNumber;

    @Column(nullable = false, length = 100)
    private String batchNumber = "";

    @Column(nullable = false, length = 30)
    private String unit;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal issuedQty;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal returnedQty = BigDecimal.ZERO;

    @Column(nullable = false, length = 30)
    private String status = "ISSUED"; // ISSUED, PARTIALLY_REVERSED, REVERSED

    @Column(nullable = false, length = 100)
    private String issuedBy;

    @Column(nullable = false, updatable = false)
    private Instant issuedAt;

    @Column(length = 500)
    private String remarks;

    @Column(length = 100)
    private String reversedBy;

    private Instant reversedAt;

    @Column(length = 500)
    private String reversalReason;

    @Column(unique = true, length = 120)
    private String idempotencyKey;

    @PrePersist
    protected void onCreate() {
        if (issuedAt == null) {
            issuedAt = Instant.now();
        }
    }

    public BigDecimal getNetIssuedQty() {
        return issuedQty.subtract(returnedQty);
    }

    public Long getId() { return id; }
    public String getIssueNumber() { return issueNumber; }
    public void setIssueNumber(String issueNumber) { this.issueNumber = issueNumber; }
    public Long getProductionOrderId() { return productionOrderId; }
    public void setProductionOrderId(Long productionOrderId) { this.productionOrderId = productionOrderId; }
    public String getProductionOrderNumber() { return productionOrderNumber; }
    public void setProductionOrderNumber(String productionOrderNumber) { this.productionOrderNumber = productionOrderNumber; }
    public String getComponentNumber() { return componentNumber; }
    public void setComponentNumber(String componentNumber) { this.componentNumber = componentNumber; }
    public String getPlantNumber() { return plantNumber; }
    public void setPlantNumber(String plantNumber) { this.plantNumber = plantNumber; }
    public String getBatchNumber() { return batchNumber; }
    public void setBatchNumber(String batchNumber) { this.batchNumber = batchNumber; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public BigDecimal getIssuedQty() { return issuedQty; }
    public void setIssuedQty(BigDecimal issuedQty) { this.issuedQty = issuedQty; }
    public BigDecimal getReturnedQty() { return returnedQty; }
    public void setReturnedQty(BigDecimal returnedQty) { this.returnedQty = returnedQty; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getIssuedBy() { return issuedBy; }
    public void setIssuedBy(String issuedBy) { this.issuedBy = issuedBy; }
    public Instant getIssuedAt() { return issuedAt; }
    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
    public String getReversedBy() { return reversedBy; }
    public void setReversedBy(String reversedBy) { this.reversedBy = reversedBy; }
    public Instant getReversedAt() { return reversedAt; }
    public void setReversedAt(Instant reversedAt) { this.reversedAt = reversedAt; }
    public String getReversalReason() { return reversalReason; }
    public void setReversalReason(String reversalReason) { this.reversalReason = reversalReason; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
}
