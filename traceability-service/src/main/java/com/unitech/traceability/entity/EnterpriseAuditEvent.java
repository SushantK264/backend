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
@Table(name = "enterprise_audit_events")
public class EnterpriseAuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String userId;

    @Column(nullable = false, length = 40)
    private String userRole;

    @Column(nullable = false, length = 40)
    private String department;

    @Column(nullable = false, length = 80)
    private String action;

    @Column(length = 60)
    private String previousStatus;

    @Column(length = 60)
    private String newStatus;

    @Column(nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(length = 80)
    private String requestNumber;

    @Column(length = 80)
    private String productSerialNumber;

    @Column(length = 100)
    private String panelNumber;

    @Column(length = 1000)
    private String details;

    @PrePersist
    protected void onCreate() {
        if (occurredAt == null) {
            occurredAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getUserRole() { return userRole; }
    public void setUserRole(String userRole) { this.userRole = userRole; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getPreviousStatus() { return previousStatus; }
    public void setPreviousStatus(String previousStatus) { this.previousStatus = previousStatus; }
    public String getNewStatus() { return newStatus; }
    public void setNewStatus(String newStatus) { this.newStatus = newStatus; }
    public Instant getOccurredAt() { return occurredAt; }
    public String getRequestNumber() { return requestNumber; }
    public void setRequestNumber(String requestNumber) { this.requestNumber = requestNumber; }
    public String getProductSerialNumber() { return productSerialNumber; }
    public void setProductSerialNumber(String productSerialNumber) { this.productSerialNumber = productSerialNumber; }
    public String getPanelNumber() { return panelNumber; }
    public void setPanelNumber(String panelNumber) { this.panelNumber = panelNumber; }
    public String getDetails() { return details; }
    public void setDetails(String details) { this.details = details; }
}
