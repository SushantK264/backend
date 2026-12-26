package com.unitech.traceability.entity;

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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "component_replacements")
public class ComponentReplacement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "finished_product_id", nullable = false)
    private FinishedProduct finishedProduct;

    @Column(nullable = false)
    private Long genealogyLinkId;

    @Column(nullable = false, length = 120)
    private String originalChildPartId;

    @Column(nullable = false, length = 100)
    private String originalComponentId;

    @Column(nullable = false, length = 255)
    private String originalComponentDescription;

    @Column(nullable = false, unique = true, length = 120)
    private String replacementChildPartId;

    @Column(nullable = false, length = 100)
    private String replacementComponentId;

    @Column(nullable = false)
    private Instant replacementDate;

    @Column(nullable = false, length = 500)
    private String replacementReason;

    @Column(nullable = false, length = 100)
    private String replacedBy;

    @Column(nullable = false, length = 100)
    private String serviceReference;

    @Column(nullable = false, length = 100)
    private String recordedBy;

    @Column(nullable = false, updatable = false)
    private Instant recordedAt;

    @PrePersist
    protected void onCreate() {
        if (recordedAt == null) {
            recordedAt = Instant.now();
        }
        if (replacementDate == null) {
            replacementDate = recordedAt;
        }
    }

    public Long getId() { return id; }
    public FinishedProduct getFinishedProduct() { return finishedProduct; }
    public void setFinishedProduct(FinishedProduct finishedProduct) { this.finishedProduct = finishedProduct; }
    public Long getGenealogyLinkId() { return genealogyLinkId; }
    public void setGenealogyLinkId(Long genealogyLinkId) { this.genealogyLinkId = genealogyLinkId; }
    public String getOriginalChildPartId() { return originalChildPartId; }
    public void setOriginalChildPartId(String originalChildPartId) { this.originalChildPartId = originalChildPartId; }
    public String getOriginalComponentId() { return originalComponentId; }
    public void setOriginalComponentId(String originalComponentId) { this.originalComponentId = originalComponentId; }
    public String getOriginalComponentDescription() { return originalComponentDescription; }
    public void setOriginalComponentDescription(String originalComponentDescription) { this.originalComponentDescription = originalComponentDescription; }
    public String getReplacementChildPartId() { return replacementChildPartId; }
    public void setReplacementChildPartId(String replacementChildPartId) { this.replacementChildPartId = replacementChildPartId; }
    public String getReplacementComponentId() { return replacementComponentId; }
    public void setReplacementComponentId(String replacementComponentId) { this.replacementComponentId = replacementComponentId; }
    public Instant getReplacementDate() { return replacementDate; }
    public void setReplacementDate(Instant replacementDate) { this.replacementDate = replacementDate; }
    public String getReplacementReason() { return replacementReason; }
    public void setReplacementReason(String replacementReason) { this.replacementReason = replacementReason; }
    public String getReplacedBy() { return replacedBy; }
    public void setReplacedBy(String replacedBy) { this.replacedBy = replacedBy; }
    public String getServiceReference() { return serviceReference; }
    public void setServiceReference(String serviceReference) { this.serviceReference = serviceReference; }
    public String getRecordedBy() { return recordedBy; }
    public void setRecordedBy(String recordedBy) { this.recordedBy = recordedBy; }
    public Instant getRecordedAt() { return recordedAt; }
}
