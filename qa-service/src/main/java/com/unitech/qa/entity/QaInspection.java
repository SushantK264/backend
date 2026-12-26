package com.unitech.qa.entity;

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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "qa_inspections")
public class QaInspection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 60)
    private String inspectionNumber;

    @Column(nullable = false)
    private Long productionOrderId;

    @Column(nullable = false, length = 80)
    private String orderNumber;

    @Column(length = 100)
    private String productNumber;

    @Column(nullable = false, length = 100)
    private String panelNumber;

    @Column(length = 50)
    private String plantNumber;

    @Column(nullable = false, length = 100)
    private String bomNumber;

    @Column(nullable = false)
    private Integer attemptNumber = 1;

    @Column(nullable = false, length = 20)
    private String result; // PASS, FAIL

    @Column(nullable = false, length = 30)
    private String status; // PASS, FAIL, HOLD, REWORK_REQUIRED, REINSPECTION_PENDING, CLOSED

    @Column(nullable = false, length = 30)
    private String disposition; // RELEASE, REWORK, SCRAP, HOLD

    @Column(nullable = false, length = 100)
    private String inspectorId;

    @Column(nullable = false, updatable = false)
    private Instant inspectedAt;

    @Column(length = 1000)
    private String remarks;

    private Long parentInspectionId;

    @OneToMany(mappedBy = "inspection", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<QaInspectionItem> items = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        if (inspectedAt == null) {
            inspectedAt = Instant.now();
        }
    }

    public void addItem(QaInspectionItem item) {
        items.add(item);
        item.setInspection(this);
    }

    public Long getId() { return id; }
    public String getInspectionNumber() { return inspectionNumber; }
    public void setInspectionNumber(String inspectionNumber) { this.inspectionNumber = inspectionNumber; }
    public Long getProductionOrderId() { return productionOrderId; }
    public void setProductionOrderId(Long productionOrderId) { this.productionOrderId = productionOrderId; }
    public String getOrderNumber() { return orderNumber; }
    public void setOrderNumber(String orderNumber) { this.orderNumber = orderNumber; }
    public String getProductNumber() { return productNumber; }
    public void setProductNumber(String productNumber) { this.productNumber = productNumber; }
    public String getPanelNumber() { return panelNumber; }
    public void setPanelNumber(String panelNumber) { this.panelNumber = panelNumber; }
    public String getPlantNumber() { return plantNumber; }
    public void setPlantNumber(String plantNumber) { this.plantNumber = plantNumber; }
    public String getBomNumber() { return bomNumber; }
    public void setBomNumber(String bomNumber) { this.bomNumber = bomNumber; }
    public Integer getAttemptNumber() { return attemptNumber; }
    public void setAttemptNumber(Integer attemptNumber) { this.attemptNumber = attemptNumber; }
    public String getResult() { return result; }
    public void setResult(String result) { this.result = result; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getDisposition() { return disposition; }
    public void setDisposition(String disposition) { this.disposition = disposition; }
    public String getInspectorId() { return inspectorId; }
    public void setInspectorId(String inspectorId) { this.inspectorId = inspectorId; }
    public Instant getInspectedAt() { return inspectedAt; }
    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
    public Long getParentInspectionId() { return parentInspectionId; }
    public void setParentInspectionId(Long parentInspectionId) { this.parentInspectionId = parentInspectionId; }
    public List<QaInspectionItem> getItems() { return items; }
}
