package com.unitech.store.entity;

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
@Table(name = "store_material_request_items")
public class StoreMaterialRequestItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id", nullable = false)
    private StoreMaterialRequest request;

    private Long bomItemId;

    @Column(nullable = false, length = 50)
    private String itemNumber;

    @Column(nullable = false, length = 100)
    private String componentNumber;

    @Column(nullable = false, length = 255)
    private String description;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal quantity;

    @Column(nullable = false, length = 30)
    private String unit;

    @Column(nullable = false, length = 120)
    private String qrCodeId;

    @Column(nullable = false)
    private boolean checked = false;

    @Column(length = 100)
    private String checkedBy;

    private Instant checkedAt;

    @Column(nullable = false)
    private boolean qrVerified = false;

    @Column(nullable = false)
    private boolean batchQr = false;

    @Column(length = 100)
    private String qrVerifiedBy;

    private Instant qrVerifiedAt;

    public Long getId() { return id; }
    public StoreMaterialRequest getRequest() { return request; }
    public void setRequest(StoreMaterialRequest request) { this.request = request; }
    public Long getBomItemId() { return bomItemId; }
    public void setBomItemId(Long bomItemId) { this.bomItemId = bomItemId; }
    public String getItemNumber() { return itemNumber; }
    public void setItemNumber(String itemNumber) { this.itemNumber = itemNumber; }
    public String getComponentNumber() { return componentNumber; }
    public void setComponentNumber(String componentNumber) { this.componentNumber = componentNumber; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public String getQrCodeId() { return qrCodeId; }
    public void setQrCodeId(String qrCodeId) { this.qrCodeId = qrCodeId; }
    public boolean isChecked() { return checked; }
    public void setChecked(boolean checked) { this.checked = checked; }
    public String getCheckedBy() { return checkedBy; }
    public void setCheckedBy(String checkedBy) { this.checkedBy = checkedBy; }
    public Instant getCheckedAt() { return checkedAt; }
    public void setCheckedAt(Instant checkedAt) { this.checkedAt = checkedAt; }
    public boolean isQrVerified() { return qrVerified; }
    public void setQrVerified(boolean qrVerified) { this.qrVerified = qrVerified; }
    public String getQrVerifiedBy() { return qrVerifiedBy; }
    public void setQrVerifiedBy(String qrVerifiedBy) { this.qrVerifiedBy = qrVerifiedBy; }
    public Instant getQrVerifiedAt() { return qrVerifiedAt; }
    public void setQrVerifiedAt(Instant qrVerifiedAt) { this.qrVerifiedAt = qrVerifiedAt; }
    public boolean isBatchQr() { return batchQr; }
    public void setBatchQr(boolean batchQr) { this.batchQr = batchQr; }
}
