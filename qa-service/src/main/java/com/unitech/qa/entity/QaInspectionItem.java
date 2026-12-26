package com.unitech.qa.entity;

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
@Table(name = "qa_inspection_items")
public class QaInspectionItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inspection_id", nullable = false)
    private QaInspection inspection;

    @Column(nullable = false, length = 50)
    private String checkCode;

    @Column(nullable = false, length = 200)
    private String checkName;

    @Column(length = 100)
    private String componentNumber;

    @Column(length = 120)
    private String qrCodeId;

    @Column(length = 100)
    private String stationName;

    @Column(length = 100)
    private String usedByOperator;

    private Instant scannedAt;

    @Column(length = 200)
    private String specification;

    @Column(length = 120)
    private String measuredValue;

    @Column(length = 30)
    private String unit;

    @Column(nullable = false, length = 20)
    private String result; // PENDING, VERIFIED, FAILED, PASS, FAIL, NA

    @Column(length = 500)
    private String rejectionReason;

    @Column(length = 500)
    private String remarks;

    @Column(length = 100)
    private String verifiedBy;

    private Instant verifiedAt;

    public Long getId() { return id; }
    public QaInspection getInspection() { return inspection; }
    public void setInspection(QaInspection inspection) { this.inspection = inspection; }
    public String getCheckCode() { return checkCode; }
    public void setCheckCode(String checkCode) { this.checkCode = checkCode; }
    public String getCheckName() { return checkName; }
    public void setCheckName(String checkName) { this.checkName = checkName; }
    public String getComponentNumber() { return componentNumber; }
    public void setComponentNumber(String componentNumber) { this.componentNumber = componentNumber; }
    public String getQrCodeId() { return qrCodeId; }
    public void setQrCodeId(String qrCodeId) { this.qrCodeId = qrCodeId; }
    public String getStationName() { return stationName; }
    public void setStationName(String stationName) { this.stationName = stationName; }
    public String getUsedByOperator() { return usedByOperator; }
    public void setUsedByOperator(String usedByOperator) { this.usedByOperator = usedByOperator; }
    public Instant getScannedAt() { return scannedAt; }
    public void setScannedAt(Instant scannedAt) { this.scannedAt = scannedAt; }
    public String getSpecification() { return specification; }
    public void setSpecification(String specification) { this.specification = specification; }
    public String getMeasuredValue() { return measuredValue; }
    public void setMeasuredValue(String measuredValue) { this.measuredValue = measuredValue; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public String getResult() { return result; }
    public void setResult(String result) { this.result = result; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
    public String getVerifiedBy() { return verifiedBy; }
    public void setVerifiedBy(String verifiedBy) { this.verifiedBy = verifiedBy; }
    public Instant getVerifiedAt() { return verifiedAt; }
    public void setVerifiedAt(Instant verifiedAt) { this.verifiedAt = verifiedAt; }
}
