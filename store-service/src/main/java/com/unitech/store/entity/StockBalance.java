package com.unitech.store.entity;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

@Entity
@Table(
    name = "stock_balances",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_stock_comp_plant_batch",
            columnNames = {"component_number", "plant_number", "batch_number"}
        )
    }
)
public class StockBalance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "component_number", nullable = false, length = 100)
    private String componentNumber;

    @Column(length = 255)
    private String componentDescription;

    @Column(name = "plant_number", nullable = false, length = 50)
    private String plantNumber = "DEFAULT";

    @Column(length = 100)
    private String storageLocation;

    @Column(name = "batch_number", nullable = false, length = 100)
    private String batchNumber = "";

    @Column(nullable = false, length = 30)
    private String unit;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal onHandQty = BigDecimal.ZERO;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal reservedQty = BigDecimal.ZERO;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal minStockQty = BigDecimal.ZERO;

    @Version
    private Long version;

    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    protected void touch() {
        updatedAt = Instant.now();
    }

    public BigDecimal getAvailableQty() {
        return onHandQty.subtract(reservedQty);
    }

    public Long getId() { return id; }
    public String getComponentNumber() { return componentNumber; }
    public void setComponentNumber(String componentNumber) { this.componentNumber = componentNumber; }
    public String getComponentDescription() { return componentDescription; }
    public void setComponentDescription(String componentDescription) { this.componentDescription = componentDescription; }
    public String getPlantNumber() { return plantNumber; }
    public void setPlantNumber(String plantNumber) { this.plantNumber = plantNumber; }
    public String getStorageLocation() { return storageLocation; }
    public void setStorageLocation(String storageLocation) { this.storageLocation = storageLocation; }
    public String getBatchNumber() { return batchNumber; }
    public void setBatchNumber(String batchNumber) { this.batchNumber = batchNumber; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public BigDecimal getOnHandQty() { return onHandQty; }
    public void setOnHandQty(BigDecimal onHandQty) { this.onHandQty = onHandQty; }
    public BigDecimal getReservedQty() { return reservedQty; }
    public void setReservedQty(BigDecimal reservedQty) { this.reservedQty = reservedQty; }
    public BigDecimal getMinStockQty() { return minStockQty; }
    public void setMinStockQty(BigDecimal minStockQty) { this.minStockQty = minStockQty; }
    public Long getVersion() { return version; }
    public Instant getUpdatedAt() { return updatedAt; }
}
