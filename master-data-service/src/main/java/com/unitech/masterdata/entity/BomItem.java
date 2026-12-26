
package com.unitech.masterdata.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Entity
@Table(
    name = "bom_items",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_bom_item_number",
            columnNames = {"bom_id", "item_number"}
        )
    }
)
public class BomItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bom_id", nullable = false)
    private Bom bom;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "component_id", nullable = false)
    private Component component;

    @NotBlank
    @Column(name = "item_number", nullable = false)
    private String itemNumber;

    @NotBlank
    @Column(nullable = false)
    private String componentNumber;

    @NotBlank
    @Column(nullable = false)
    private String description;

    @NotNull
    @DecimalMin(value = "0.0", inclusive = false)
    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal quantity;

    @NotBlank
    @Column(nullable = false)
    private String unit;

    @Column(length = 50)
    private String lineItemNumber;

    private Integer unitIndex = 1;

    private Integer unitTotal = 1;

    @Column(precision = 15, scale = 3)
    private BigDecimal requiredLineQty;

    @Column(nullable = false)
    private boolean batchQr = false;

    @Column(unique = true, nullable = false)
    private String qrCodeId;

    private LocalDateTime createdAt;

    @PrePersist
    public void onCreate() {
        createdAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    public Long getId() {
        return id;
    }

    public Bom getBom() {
        return bom;
    }

    public void setBom(Bom bom) {
        this.bom = bom;
    }

    public Component getComponent() {
        return component;
    }

    public void setComponent(Component component) {
        this.component = component;
    }

    public String getItemNumber() {
        return itemNumber;
    }

    public void setItemNumber(String itemNumber) {
        this.itemNumber = itemNumber;
    }

    public String getComponentNumber() {
        return componentNumber;
    }

    public void setComponentNumber(String componentNumber) {
        this.componentNumber = componentNumber;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public void setQuantity(BigDecimal quantity) {
        this.quantity = quantity;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public String getQrCodeId() {
        return qrCodeId;
    }

    public void setQrCodeId(String qrCodeId) {
        this.qrCodeId = qrCodeId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public String getLineItemNumber() { return lineItemNumber; }
    public void setLineItemNumber(String lineItemNumber) { this.lineItemNumber = lineItemNumber; }
    public Integer getUnitIndex() { return unitIndex; }
    public void setUnitIndex(Integer unitIndex) { this.unitIndex = unitIndex; }
    public Integer getUnitTotal() { return unitTotal; }
    public void setUnitTotal(Integer unitTotal) { this.unitTotal = unitTotal; }
    public BigDecimal getRequiredLineQty() { return requiredLineQty; }
    public void setRequiredLineQty(BigDecimal requiredLineQty) { this.requiredLineQty = requiredLineQty; }
    public boolean isBatchQr() { return batchQr; }
    public void setBatchQr(boolean batchQr) { this.batchQr = batchQr; }
}
