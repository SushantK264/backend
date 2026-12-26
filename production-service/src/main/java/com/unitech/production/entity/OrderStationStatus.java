package com.unitech.production.entity;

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
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
    name = "order_station_statuses",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_order_station", columnNames = {"production_order_id", "station_id"})
    }
)
public class OrderStationStatus {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "production_order_id", nullable = false)
    private ProductionOrder productionOrder;

    @Column(name = "station_id", nullable = false)
    private Long stationId;

    @Column(nullable = false, length = 100)
    private String stationName;

    @Column(length = 100)
    private String assignedOperator;

    @Column(nullable = false, length = 40)
    private String status = "PENDING"; // PENDING, IN_PROGRESS, STATION_COMPLETED

    @Column(length = 100)
    private String completedBy;

    private Instant completedAt;

    public Long getId() { return id; }
    public ProductionOrder getProductionOrder() { return productionOrder; }
    public void setProductionOrder(ProductionOrder productionOrder) { this.productionOrder = productionOrder; }
    public Long getStationId() { return stationId; }
    public void setStationId(Long stationId) { this.stationId = stationId; }
    public String getStationName() { return stationName; }
    public void setStationName(String stationName) { this.stationName = stationName; }
    public String getAssignedOperator() { return assignedOperator; }
    public void setAssignedOperator(String assignedOperator) { this.assignedOperator = assignedOperator; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getCompletedBy() { return completedBy; }
    public void setCompletedBy(String completedBy) { this.completedBy = completedBy; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
