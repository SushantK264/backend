package com.unitech.masterdata.dto;

import jakarta.validation.constraints.Size;

public class BomUploadRequest {

    @Size(max = 100)
    private String bomNumber;

    @Size(max = 100)
    private String panelNumber;

    @Size(max = 50)
    private String plantNumber;

    @Size(max = 100)
    private String productNumber;

    private String description;

    @Size(max = 30)
    private String revision;

    @Size(max = 30)
    private String status;

    public String getBomNumber() { return bomNumber; }
    public void setBomNumber(String bomNumber) { this.bomNumber = bomNumber; }
    public String getPanelNumber() { return panelNumber; }
    public void setPanelNumber(String panelNumber) { this.panelNumber = panelNumber; }
    public String getPlantNumber() { return plantNumber; }
    public void setPlantNumber(String plantNumber) { this.plantNumber = plantNumber; }
    public String getProductNumber() { return productNumber; }
    public void setProductNumber(String productNumber) { this.productNumber = productNumber; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getRevision() { return revision; }
    public void setRevision(String revision) { this.revision = revision; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
