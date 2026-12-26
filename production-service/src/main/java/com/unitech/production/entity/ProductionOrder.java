package com.unitech.production.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "production_orders")
public class ProductionOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 80)
    private String orderNumber;

    @Column(length = 100)
    private String productNumber;

    @Column(nullable = false, length = 100)
    private String panelNumber;

    @Column(nullable = false, length = 50)
    private String plantNumber;

    @Column(nullable = false)
    private Long bomId;

    @Column(nullable = false, length = 100)
    private String bomNumber;

    @Column(length = 50)
    private String bomRevision;

    @Column(columnDefinition = "LONGTEXT")
    private String bomSnapshotJson;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal plannedQty = BigDecimal.ONE;

    @Column(nullable = false, length = 30)
    private String status = "RELEASED";

    @Column(length = 100)
    private String assignedOperator;

    @Column(nullable = false, length = 100)
    private String createdBy;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private Instant startedAt;

    private Instant completedAt;

    @Column(length = 100)
    private String completedBy;

    @Column(nullable = false)
    private boolean exceptionApproved = false;

    @Column(length = 500)
    private String exceptionReason;

    @Column(length = 100)
    private String exceptionApprovedBy;

    @Column(length = 80)
    private String storeRequestNumber;

    @Column(length = 100)
    private String storeCompletedBy;

    private Instant storeSubmittedAt;

    private Instant storeCompletedAt;

    @Column(length = 100)
    private String materialReceivedBy;

    private Instant materialReceivedAt;

    @OneToMany(mappedBy = "productionOrder", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("itemNumber ASC")
    private List<ProductionOrderLine> lines = new ArrayList<>();

    @OneToMany(mappedBy = "productionOrder", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("stationId ASC")
    private List<OrderStationStatus> stationStatuses = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public void addLine(ProductionOrderLine line) {
        lines.add(line);
        line.setProductionOrder(this);
    }

    public void addStationStatus(OrderStationStatus statusRow) {
        stationStatuses.add(statusRow);
        statusRow.setProductionOrder(this);
    }

    public Long getId() { return id; }
    public String getOrderNumber() { return orderNumber; }
    public void setOrderNumber(String orderNumber) { this.orderNumber = orderNumber; }
    public String getProductNumber() { return productNumber; }
    public void setProductNumber(String productNumber) { this.productNumber = productNumber; }
    public String getPanelNumber() { return panelNumber; }
    public void setPanelNumber(String panelNumber) { this.panelNumber = panelNumber; }
    public String getPlantNumber() { return plantNumber; }
    public void setPlantNumber(String plantNumber) { this.plantNumber = plantNumber; }
    public Long getBomId() { return bomId; }
    public void setBomId(Long bomId) { this.bomId = bomId; }
    public String getBomNumber() { return bomNumber; }
    public void setBomNumber(String bomNumber) { this.bomNumber = bomNumber; }
    public String getBomRevision() { return bomRevision; }
    public void setBomRevision(String bomRevision) { this.bomRevision = bomRevision; }
    public String getBomSnapshotJson() { return bomSnapshotJson; }
    public void setBomSnapshotJson(String bomSnapshotJson) { this.bomSnapshotJson = bomSnapshotJson; }
    public BigDecimal getPlannedQty() { return plannedQty; }
    public void setPlannedQty(BigDecimal plannedQty) { this.plannedQty = plannedQty; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getAssignedOperator() { return assignedOperator; }
    public void setAssignedOperator(String assignedOperator) { this.assignedOperator = assignedOperator; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public String getCompletedBy() { return completedBy; }
    public void setCompletedBy(String completedBy) { this.completedBy = completedBy; }
    public boolean isExceptionApproved() { return exceptionApproved; }
    public void setExceptionApproved(boolean exceptionApproved) { this.exceptionApproved = exceptionApproved; }
    public String getExceptionReason() { return exceptionReason; }
    public void setExceptionReason(String exceptionReason) { this.exceptionReason = exceptionReason; }
    public String getExceptionApprovedBy() { return exceptionApprovedBy; }
    public void setExceptionApprovedBy(String exceptionApprovedBy) { this.exceptionApprovedBy = exceptionApprovedBy; }
    public String getStoreRequestNumber() { return storeRequestNumber; }
    public void setStoreRequestNumber(String storeRequestNumber) { this.storeRequestNumber = storeRequestNumber; }
    public String getStoreCompletedBy() { return storeCompletedBy; }
    public void setStoreCompletedBy(String storeCompletedBy) { this.storeCompletedBy = storeCompletedBy; }
    public Instant getStoreSubmittedAt() { return storeSubmittedAt; }
    public void setStoreSubmittedAt(Instant storeSubmittedAt) { this.storeSubmittedAt = storeSubmittedAt; }
    public Instant getStoreCompletedAt() { return storeCompletedAt; }
    public void setStoreCompletedAt(Instant storeCompletedAt) { this.storeCompletedAt = storeCompletedAt; }
    public String getMaterialReceivedBy() { return materialReceivedBy; }
    public void setMaterialReceivedBy(String materialReceivedBy) { this.materialReceivedBy = materialReceivedBy; }
    public Instant getMaterialReceivedAt() { return materialReceivedAt; }
    public void setMaterialReceivedAt(Instant materialReceivedAt) { this.materialReceivedAt = materialReceivedAt; }
    public List<ProductionOrderLine> getLines() { return lines; }
    public List<OrderStationStatus> getStationStatuses() { return stationStatuses; }
}
