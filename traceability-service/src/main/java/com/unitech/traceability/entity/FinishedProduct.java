package com.unitech.traceability.entity;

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
@Table(name = "finished_products")
public class FinishedProduct {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 80)
    private String productUid;

    @Column(length = 100)
    private String productNumber;

    @Column(nullable = false, length = 100)
    private String panelNumber;

    @Column(nullable = false, length = 50)
    private String plantNumber;

    @Column(nullable = false, unique = true)
    private Long productionOrderId;

    @Column(nullable = false, length = 80)
    private String productionOrderNumber;

    @Column(nullable = false)
    private Long bomId;

    @Column(nullable = false, length = 100)
    private String bomNumber;

    @Column(length = 50)
    private String bomRevision;

    @Column(nullable = false, unique = true, length = 120)
    private String mainQrId;

    private Instant productionStartedAt;
    private Instant productionCompletedAt;

    @Column(length = 500)
    private String productionOperator;

    @Column(nullable = false, length = 30)
    private String qaStatus;

    @Column(length = 60)
    private String latestInspectionNumber;

    @Column(length = 100)
    private String qaInspector;

    private Instant qaInspectedAt;

    @Column(nullable = false, length = 30)
    private String releaseStatus = "RELEASED";

    @Column(nullable = false, length = 100)
    private String releasedBy;

    @Column(length = 80)
    private String storeRequestNumber;

    @Column(length = 100)
    private String storeIssuedBy;

    private Instant storeIssuedAt;

    @Column(length = 30)
    private String deliveryStatus = "NOT_DELIVERED"; // NOT_DELIVERED, DELIVERED

    private Instant deliveryDate;

    @Column(length = 150)
    private String customerName;

    @Column(length = 100)
    private String deliveryReferenceNumber;

    @Column(length = 100)
    private String deliveredBy;

    private Instant deliveryRecordedAt;

    @Column(nullable = false)
    private boolean hasReplacement = false;

    private Instant latestReplacementAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(unique = true, length = 120)
    private String idempotencyKey;

    @OneToMany(mappedBy = "finishedProduct", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("itemNumber ASC")
    private List<GenealogyLink> genealogyLinks = new ArrayList<>();

    @OneToMany(mappedBy = "finishedProduct", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    @OrderBy("replacementDate DESC")
    private List<ComponentReplacement> replacements = new ArrayList<>();

    @OneToMany(mappedBy = "finishedProduct", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("eventTime ASC")
    private List<TraceabilityEvent> events = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public void addGenealogyLink(GenealogyLink link) {
        genealogyLinks.add(link);
        link.setFinishedProduct(this);
    }

    public void addEvent(TraceabilityEvent event) {
        events.add(event);
        event.setFinishedProduct(this);
    }

    public void addReplacement(ComponentReplacement replacement) {
        replacements.add(replacement);
        replacement.setFinishedProduct(this);
    }

    public Long getId() { return id; }
    public String getProductUid() { return productUid; }
    public void setProductUid(String productUid) { this.productUid = productUid; }
    public String getProductNumber() { return productNumber; }
    public void setProductNumber(String productNumber) { this.productNumber = productNumber; }
    public String getPanelNumber() { return panelNumber; }
    public void setPanelNumber(String panelNumber) { this.panelNumber = panelNumber; }
    public String getPlantNumber() { return plantNumber; }
    public void setPlantNumber(String plantNumber) { this.plantNumber = plantNumber; }
    public Long getProductionOrderId() { return productionOrderId; }
    public void setProductionOrderId(Long productionOrderId) { this.productionOrderId = productionOrderId; }
    public String getProductionOrderNumber() { return productionOrderNumber; }
    public void setProductionOrderNumber(String productionOrderNumber) { this.productionOrderNumber = productionOrderNumber; }
    public Long getBomId() { return bomId; }
    public void setBomId(Long bomId) { this.bomId = bomId; }
    public String getBomNumber() { return bomNumber; }
    public void setBomNumber(String bomNumber) { this.bomNumber = bomNumber; }
    public String getBomRevision() { return bomRevision; }
    public void setBomRevision(String bomRevision) { this.bomRevision = bomRevision; }
    public String getMainQrId() { return mainQrId; }
    public void setMainQrId(String mainQrId) { this.mainQrId = mainQrId; }
    public Instant getProductionStartedAt() { return productionStartedAt; }
    public void setProductionStartedAt(Instant productionStartedAt) { this.productionStartedAt = productionStartedAt; }
    public Instant getProductionCompletedAt() { return productionCompletedAt; }
    public void setProductionCompletedAt(Instant productionCompletedAt) { this.productionCompletedAt = productionCompletedAt; }
    public String getProductionOperator() { return productionOperator; }
    public void setProductionOperator(String productionOperator) { this.productionOperator = productionOperator; }
    public String getQaStatus() { return qaStatus; }
    public void setQaStatus(String qaStatus) { this.qaStatus = qaStatus; }
    public String getLatestInspectionNumber() { return latestInspectionNumber; }
    public void setLatestInspectionNumber(String latestInspectionNumber) { this.latestInspectionNumber = latestInspectionNumber; }
    public String getQaInspector() { return qaInspector; }
    public void setQaInspector(String qaInspector) { this.qaInspector = qaInspector; }
    public Instant getQaInspectedAt() { return qaInspectedAt; }
    public void setQaInspectedAt(Instant qaInspectedAt) { this.qaInspectedAt = qaInspectedAt; }
    public String getReleaseStatus() { return releaseStatus; }
    public void setReleaseStatus(String releaseStatus) { this.releaseStatus = releaseStatus; }
    public String getReleasedBy() { return releasedBy; }
    public void setReleasedBy(String releasedBy) { this.releasedBy = releasedBy; }
    public String getStoreRequestNumber() { return storeRequestNumber; }
    public void setStoreRequestNumber(String storeRequestNumber) { this.storeRequestNumber = storeRequestNumber; }
    public String getStoreIssuedBy() { return storeIssuedBy; }
    public void setStoreIssuedBy(String storeIssuedBy) { this.storeIssuedBy = storeIssuedBy; }
    public Instant getStoreIssuedAt() { return storeIssuedAt; }
    public void setStoreIssuedAt(Instant storeIssuedAt) { this.storeIssuedAt = storeIssuedAt; }
    public String getDeliveryStatus() { return deliveryStatus; }
    public void setDeliveryStatus(String deliveryStatus) { this.deliveryStatus = deliveryStatus; }
    public Instant getDeliveryDate() { return deliveryDate; }
    public void setDeliveryDate(Instant deliveryDate) { this.deliveryDate = deliveryDate; }
    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }
    public String getDeliveryReferenceNumber() { return deliveryReferenceNumber; }
    public void setDeliveryReferenceNumber(String deliveryReferenceNumber) { this.deliveryReferenceNumber = deliveryReferenceNumber; }
    public String getDeliveredBy() { return deliveredBy; }
    public void setDeliveredBy(String deliveredBy) { this.deliveredBy = deliveredBy; }
    public Instant getDeliveryRecordedAt() { return deliveryRecordedAt; }
    public void setDeliveryRecordedAt(Instant deliveryRecordedAt) { this.deliveryRecordedAt = deliveryRecordedAt; }
    public boolean isHasReplacement() { return hasReplacement; }
    public void setHasReplacement(boolean hasReplacement) { this.hasReplacement = hasReplacement; }
    public Instant getLatestReplacementAt() { return latestReplacementAt; }
    public void setLatestReplacementAt(Instant latestReplacementAt) { this.latestReplacementAt = latestReplacementAt; }
    public Instant getCreatedAt() { return createdAt; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public List<GenealogyLink> getGenealogyLinks() { return genealogyLinks; }
    public List<ComponentReplacement> getReplacements() { return replacements; }
    public List<TraceabilityEvent> getEvents() { return events; }
}
