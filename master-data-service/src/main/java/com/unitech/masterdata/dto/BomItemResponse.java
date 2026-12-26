package com.unitech.masterdata.dto;

import java.math.BigDecimal;

public class BomItemResponse {

    private Long id;
    private Long bomId;
    private String bomNumber;
    private String panelNumber;
    private String plantNumber;
    private String productNumber;
    private String bomRevision;
    private String bomStatus;
    private String itemNumber;
    private String lineItemNumber;
    private Integer unitIndex;
    private Integer unitTotal;
    private BigDecimal requiredLineQty;
    private boolean batchQr;
    private String componentNumber;
    private String description;
    private BigDecimal quantity;
    private String unit;
    private String qrCodeId;
    private String qrCodeBase64;
    private String compactQrCodeBase64;

    public BomItemResponse(
            Long id,
            Long bomId,
            String bomNumber,
            String panelNumber,
            String plantNumber,
            String productNumber,
            String bomRevision,
            String bomStatus,
            String itemNumber,
            String componentNumber,
            String description,
            BigDecimal quantity,
            String unit,
            String qrCodeId,
            String qrCodeBase64) {
        this.id = id;
        this.bomId = bomId;
        this.bomNumber = bomNumber;
        this.panelNumber = panelNumber;
        this.plantNumber = plantNumber;
        this.productNumber = productNumber;
        this.bomRevision = bomRevision;
        this.bomStatus = bomStatus;
        this.itemNumber = itemNumber;
        this.componentNumber = componentNumber;
        this.description = description;
        this.quantity = quantity;
        this.unit = unit;
        this.qrCodeId = qrCodeId;
        this.qrCodeBase64 = qrCodeBase64;
    }

    public BomItemResponse(
            Long id,
            String bomNumber,
            String panelNumber,
            String itemNumber,
            String componentNumber,
            String description,
            BigDecimal quantity,
            String unit,
            String qrCodeId,
            String qrCodeBase64) {
        this(id, null, bomNumber, panelNumber, null, null, null, null,
                itemNumber, componentNumber, description, quantity, unit, qrCodeId, qrCodeBase64);
    }

    public Long getId() { return id; }
    public Long getBomId() { return bomId; }
    public String getBomNumber() { return bomNumber; }
    public String getPanelNumber() { return panelNumber; }
    public String getPlantNumber() { return plantNumber; }
    public String getProductNumber() { return productNumber; }
    public String getBomRevision() { return bomRevision; }
    public String getBomStatus() { return bomStatus; }
    public String getItemNumber() { return itemNumber; }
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
    public String getComponentNumber() { return componentNumber; }
    public String getDescription() { return description; }
    public BigDecimal getQuantity() { return quantity; }
    public String getUnit() { return unit; }
    public String getQrCodeId() { return qrCodeId; }
    public String getQrCodeBase64() { return qrCodeBase64; }
    public String getCompactQrCodeBase64() { return compactQrCodeBase64; }
    public void setCompactQrCodeBase64(String compactQrCodeBase64) { this.compactQrCodeBase64 = compactQrCodeBase64; }
}
