package com.unitech.masterdata.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

public class StickerPrintRequest {

    private Long bomId;
    private String requestNumber;

    @NotBlank(message = "printType is required")
    private String printType; // PRINT_ALL, INDIVIDUAL, REPRINT_ALL, REPRINT_INDIVIDUAL

    private String reprintReason;
    private String printerName;

    @NotEmpty(message = "qrCodeIds cannot be empty")
    private List<String> qrCodeIds;

    public Long getBomId() { return bomId; }
    public void setBomId(Long bomId) { this.bomId = bomId; }
    public String getRequestNumber() { return requestNumber; }
    public void setRequestNumber(String requestNumber) { this.requestNumber = requestNumber; }
    public String getPrintType() { return printType; }
    public void setPrintType(String printType) { this.printType = printType; }
    public String getReprintReason() { return reprintReason; }
    public void setReprintReason(String reprintReason) { this.reprintReason = reprintReason; }
    public String getPrinterName() { return printerName; }
    public void setPrinterName(String printerName) { this.printerName = printerName; }
    public List<String> getQrCodeIds() { return qrCodeIds; }
    public void setQrCodeIds(List<String> qrCodeIds) { this.qrCodeIds = qrCodeIds; }
}
