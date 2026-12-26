package com.unitech.masterdata.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "sticker_print_history")
public class StickerPrintHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long bomId;

    @Column(nullable = false, length = 100)
    private String bomNumber;

    @Column(nullable = false, length = 100)
    private String panelNumber;

    @Column(length = 80)
    private String requestNumber;

    @Column(nullable = false, length = 120)
    private String qrCodeId;

    @Column(nullable = false, length = 100)
    private String componentNumber;

    @Column(nullable = false, length = 40)
    private String printType; // PRINT_ALL, INDIVIDUAL, REPRINT_ALL, REPRINT_INDIVIDUAL

    @Column(nullable = false)
    private Integer copyNumber = 1;

    @Column(length = 500)
    private String reprintReason;

    @Column(length = 120)
    private String printerName;

    @Column(nullable = false, length = 100)
    private String printedBy;

    @Column(nullable = false, updatable = false)
    private Instant printedAt;

    @PrePersist
    protected void onCreate() {
        if (printedAt == null) {
            printedAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public Long getBomId() { return bomId; }
    public void setBomId(Long bomId) { this.bomId = bomId; }
    public String getBomNumber() { return bomNumber; }
    public void setBomNumber(String bomNumber) { this.bomNumber = bomNumber; }
    public String getPanelNumber() { return panelNumber; }
    public void setPanelNumber(String panelNumber) { this.panelNumber = panelNumber; }
    public String getRequestNumber() { return requestNumber; }
    public void setRequestNumber(String requestNumber) { this.requestNumber = requestNumber; }
    public String getQrCodeId() { return qrCodeId; }
    public void setQrCodeId(String qrCodeId) { this.qrCodeId = qrCodeId; }
    public String getComponentNumber() { return componentNumber; }
    public void setComponentNumber(String componentNumber) { this.componentNumber = componentNumber; }
    public String getPrintType() { return printType; }
    public void setPrintType(String printType) { this.printType = printType; }
    public Integer getCopyNumber() { return copyNumber; }
    public void setCopyNumber(Integer copyNumber) { this.copyNumber = copyNumber; }
    public String getReprintReason() { return reprintReason; }
    public void setReprintReason(String reprintReason) { this.reprintReason = reprintReason; }
    public String getPrinterName() { return printerName; }
    public void setPrinterName(String printerName) { this.printerName = printerName; }
    public String getPrintedBy() { return printedBy; }
    public void setPrintedBy(String printedBy) { this.printedBy = printedBy; }
    public Instant getPrintedAt() { return printedAt; }
}
