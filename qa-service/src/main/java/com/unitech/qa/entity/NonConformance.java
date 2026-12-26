package com.unitech.qa.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "non_conformances")
public class NonConformance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 60)
    private String ncrNumber;

    @Column(nullable = false)
    private Long inspectionId;

    @Column(nullable = false, length = 60)
    private String inspectionNumber;

    @Column(nullable = false)
    private Long productionOrderId;

    @Column(nullable = false, length = 80)
    private String orderNumber;

    @Column(nullable = false, length = 60)
    private String defectCode;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(nullable = false, length = 30)
    private String severity; // MINOR, MAJOR, CRITICAL

    @Column(nullable = false, length = 30)
    private String disposition; // REWORK, SCRAP, HOLD, USE_AS_IS

    @Column(nullable = false, length = 30)
    private String status = "OPEN"; // OPEN, IN_REWORK, REINSPECTION_PENDING, CLOSED

    @Column(length = 1000)
    private String actionRemarks;

    @Column(nullable = false, length = 100)
    private String createdBy;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(length = 100)
    private String closedBy;

    private Instant closedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public String getNcrNumber() { return ncrNumber; }
    public void setNcrNumber(String ncrNumber) { this.ncrNumber = ncrNumber; }
    public Long getInspectionId() { return inspectionId; }
    public void setInspectionId(Long inspectionId) { this.inspectionId = inspectionId; }
    public String getInspectionNumber() { return inspectionNumber; }
    public void setInspectionNumber(String inspectionNumber) { this.inspectionNumber = inspectionNumber; }
    public Long getProductionOrderId() { return productionOrderId; }
    public void setProductionOrderId(Long productionOrderId) { this.productionOrderId = productionOrderId; }
    public String getOrderNumber() { return orderNumber; }
    public void setOrderNumber(String orderNumber) { this.orderNumber = orderNumber; }
    public String getDefectCode() { return defectCode; }
    public void setDefectCode(String defectCode) { this.defectCode = defectCode; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getDisposition() { return disposition; }
    public void setDisposition(String disposition) { this.disposition = disposition; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getActionRemarks() { return actionRemarks; }
    public void setActionRemarks(String actionRemarks) { this.actionRemarks = actionRemarks; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public String getClosedBy() { return closedBy; }
    public void setClosedBy(String closedBy) { this.closedBy = closedBy; }
    public Instant getClosedAt() { return closedAt; }
    public void setClosedAt(Instant closedAt) { this.closedAt = closedAt; }
}
