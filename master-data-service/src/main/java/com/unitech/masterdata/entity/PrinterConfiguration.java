package com.unitech.masterdata.entity;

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

@Entity
@Table(name = "printer_configurations")
public class PrinterConfiguration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String configName = "DEFAULT_THERMAL";

    @Column(nullable = false, length = 120)
    private String printerModel = "Posiflow / TSC 100x20mm Label Printer";

    @Column(nullable = false, length = 30)
    private String paperMode = "thermal"; // thermal | sheet

    @Column(nullable = false)
    private Integer dpi = 300;

    @Column(nullable = false)
    private Integer widthMm = 100;

    @Column(nullable = false)
    private Integer heightMm = 20;

    @Column(nullable = false, precision = 6, scale = 2)
    private BigDecimal offsetXMm = BigDecimal.ZERO;

    @Column(nullable = false, precision = 6, scale = 2)
    private BigDecimal offsetYMm = BigDecimal.ZERO;

    @Column(nullable = false)
    private boolean showCompanyHeader = true;

    @Column(length = 100)
    private String updatedBy;

    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    protected void onTouch() {
        updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getConfigName() { return configName; }
    public void setConfigName(String configName) { this.configName = configName; }
    public String getPrinterModel() { return printerModel; }
    public void setPrinterModel(String printerModel) { this.printerModel = printerModel; }
    public String getPaperMode() { return paperMode; }
    public void setPaperMode(String paperMode) { this.paperMode = paperMode; }
    public Integer getDpi() { return dpi; }
    public void setDpi(Integer dpi) { this.dpi = dpi; }
    public Integer getWidthMm() { return widthMm; }
    public void setWidthMm(Integer widthMm) { this.widthMm = widthMm; }
    public Integer getHeightMm() { return heightMm; }
    public void setHeightMm(Integer heightMm) { this.heightMm = heightMm; }
    public BigDecimal getOffsetXMm() { return offsetXMm; }
    public void setOffsetXMm(BigDecimal offsetXMm) { this.offsetXMm = offsetXMm; }
    public BigDecimal getOffsetYMm() { return offsetYMm; }
    public void setOffsetYMm(BigDecimal offsetYMm) { this.offsetYMm = offsetYMm; }
    public boolean isShowCompanyHeader() { return showCompanyHeader; }
    public void setShowCompanyHeader(boolean showCompanyHeader) { this.showCompanyHeader = showCompanyHeader; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    public Instant getUpdatedAt() { return updatedAt; }
}
