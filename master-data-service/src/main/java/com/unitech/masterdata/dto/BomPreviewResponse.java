package com.unitech.masterdata.dto;

import java.math.BigDecimal;
import java.util.List;

public class BomPreviewResponse {

    private boolean valid;
    private String bomNumber;
    private String panelNumber;
    private String plantNumber;
    private String productNumber;
    private String revision;
    private int totalRows;
    private int totalPhysicalParts;
    private List<RowError> errors;
    private List<PreviewRow> items;

    public BomPreviewResponse(
            boolean valid,
            String bomNumber,
            String panelNumber,
            String plantNumber,
            String productNumber,
            String revision,
            int totalRows,
            int totalPhysicalParts,
            List<RowError> errors,
            List<PreviewRow> items) {
        this.valid = valid;
        this.bomNumber = bomNumber;
        this.panelNumber = panelNumber;
        this.plantNumber = plantNumber;
        this.productNumber = productNumber;
        this.revision = revision;
        this.totalRows = totalRows;
        this.totalPhysicalParts = totalPhysicalParts;
        this.errors = errors;
        this.items = items;
    }

    public BomPreviewResponse(
            boolean valid,
            String bomNumber,
            String panelNumber,
            String plantNumber,
            String productNumber,
            String revision,
            int totalRows,
            List<RowError> errors,
            List<PreviewRow> items) {
        this(valid, bomNumber, panelNumber, plantNumber, productNumber, revision, totalRows, totalRows, errors, items);
    }

    public boolean isValid() { return valid; }
    public String getBomNumber() { return bomNumber; }
    public String getPanelNumber() { return panelNumber; }
    public String getPlantNumber() { return plantNumber; }
    public String getProductNumber() { return productNumber; }
    public String getRevision() { return revision; }
    public int getTotalRows() { return totalRows; }
    public int getTotalPhysicalParts() { return totalPhysicalParts; }
    public List<RowError> getErrors() { return errors; }
    public List<PreviewRow> getItems() { return items; }

    public record RowError(int rowNumber, String field, String code, String message) {}

    public record PreviewRow(
            int rowNumber,
            String panelNumber,
            String plantNumber,
            String itemNumber,
            String componentNumber,
            String description,
            BigDecimal quantity,
            String unit) {}
}
