package com.unitech.traceability.entity;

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
@Table(name = "genealogy_links")
public class GenealogyLink {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "finished_product_id", nullable = false)
    private FinishedProduct finishedProduct;

    @Column(nullable = false)
    private Long bomItemRef;

    @Column(nullable = false, length = 50)
    private String itemNumber;

    @Column(nullable = false, length = 100)
    private String componentNumber;

    @Column(nullable = false, length = 255)
    private String componentDescription;

    @Column(nullable = false, length = 120)
    private String qrCodeId;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal requiredQty;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal assignedQty;

    @Column(nullable = false, length = 30)
    private String unit;

    @Column(length = 80)
    private String storeIssueRef;

    @Column(length = 100)
    private String stationName;

    @Column(length = 100)
    private String scannedBy;

    private Instant scannedAt;

    private Long productionAssignmentRef;

    @Column(length = 30)
    private String consumptionMethod = "QR_SCAN";

    @Column(length = 30)
    private String lifecycleStatus = "ACTIVE"; // ACTIVE, REPLACED

    public Long getId() { return id; }
    public FinishedProduct getFinishedProduct() { return finishedProduct; }
    public void setFinishedProduct(FinishedProduct finishedProduct) { this.finishedProduct = finishedProduct; }
    public Long getBomItemRef() { return bomItemRef; }
    public void setBomItemRef(Long bomItemRef) { this.bomItemRef = bomItemRef; }
    public String getItemNumber() { return itemNumber; }
    public void setItemNumber(String itemNumber) { this.itemNumber = itemNumber; }
    public String getComponentNumber() { return componentNumber; }
    public void setComponentNumber(String componentNumber) { this.componentNumber = componentNumber; }
    public String getComponentDescription() { return componentDescription; }
    public void setComponentDescription(String componentDescription) { this.componentDescription = componentDescription; }
    public String getQrCodeId() { return qrCodeId; }
    public void setQrCodeId(String qrCodeId) { this.qrCodeId = qrCodeId; }
    public BigDecimal getRequiredQty() { return requiredQty; }
    public void setRequiredQty(BigDecimal requiredQty) { this.requiredQty = requiredQty; }
    public BigDecimal getAssignedQty() { return assignedQty; }
    public void setAssignedQty(BigDecimal assignedQty) { this.assignedQty = assignedQty; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public String getStoreIssueRef() { return storeIssueRef; }
    public void setStoreIssueRef(String storeIssueRef) { this.storeIssueRef = storeIssueRef; }
    public String getStationName() { return stationName; }
    public void setStationName(String stationName) { this.stationName = stationName; }
    public String getScannedBy() { return scannedBy; }
    public void setScannedBy(String scannedBy) { this.scannedBy = scannedBy; }
    public Instant getScannedAt() { return scannedAt; }
    public void setScannedAt(Instant scannedAt) { this.scannedAt = scannedAt; }
    public Long getProductionAssignmentRef() { return productionAssignmentRef; }
    public void setProductionAssignmentRef(Long productionAssignmentRef) { this.productionAssignmentRef = productionAssignmentRef; }
    public String getConsumptionMethod() { return consumptionMethod; }
    public void setConsumptionMethod(String consumptionMethod) { this.consumptionMethod = consumptionMethod; }
    public String getLifecycleStatus() { return lifecycleStatus; }
    public void setLifecycleStatus(String lifecycleStatus) { this.lifecycleStatus = lifecycleStatus; }
}
