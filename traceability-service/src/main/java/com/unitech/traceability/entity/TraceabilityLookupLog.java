package com.unitech.traceability.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "traceability_lookup_logs")
public class TraceabilityLookupLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String mainQrId;

    @Column(nullable = false, length = 80)
    private String productUid;

    @Column(nullable = false, length = 100)
    private String lookedUpBy;

    @Column(nullable = false, updatable = false)
    private Instant lookedUpAt;

    @PrePersist
    protected void onCreate() {
        if (lookedUpAt == null) {
            lookedUpAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public String getMainQrId() { return mainQrId; }
    public void setMainQrId(String mainQrId) { this.mainQrId = mainQrId; }
    public String getProductUid() { return productUid; }
    public void setProductUid(String productUid) { this.productUid = productUid; }
    public String getLookedUpBy() { return lookedUpBy; }
    public void setLookedUpBy(String lookedUpBy) { this.lookedUpBy = lookedUpBy; }
    public Instant getLookedUpAt() { return lookedUpAt; }
}
