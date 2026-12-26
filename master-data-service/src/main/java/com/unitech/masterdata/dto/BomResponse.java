package com.unitech.masterdata.dto;

import java.time.LocalDateTime;
import java.util.List;

public class BomResponse {

    private Long id;
    private String bomNumber;
    private String panelNumber;
    private String plantNumber;
    private String productNumber;
    private String description;
    private String revision;
    private String status;
    private String uploadedBy;
    private LocalDateTime uploadedAt;
    private List<BomItemResponse> items;

    public BomResponse(
            Long id,
            String bomNumber,
            String panelNumber,
            String plantNumber,
            String productNumber,
            String description,
            String revision,
            String status,
            String uploadedBy,
            LocalDateTime uploadedAt,
            List<BomItemResponse> items) {
        this.id = id;
        this.bomNumber = bomNumber;
        this.panelNumber = panelNumber;
        this.plantNumber = plantNumber;
        this.productNumber = productNumber;
        this.description = description;
        this.revision = revision;
        this.status = status;
        this.uploadedBy = uploadedBy;
        this.uploadedAt = uploadedAt;
        this.items = items;
    }

    public Long getId() { return id; }
    public String getBomNumber() { return bomNumber; }
    public String getPanelNumber() { return panelNumber; }
    public String getPlantNumber() { return plantNumber; }
    public String getProductNumber() { return productNumber; }
    public String getDescription() { return description; }
    public String getRevision() { return revision; }
    public String getStatus() { return status; }
    public String getUploadedBy() { return uploadedBy; }
    public LocalDateTime getUploadedAt() { return uploadedAt; }
    public List<BomItemResponse> getItems() { return items; }
}
