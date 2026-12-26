package com.unitech.masterdata.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public class BomUpdateRequest {

    @NotBlank(message = "Panel number is required")
    private String panelNumber;

    @NotBlank(message = "Plant number is required")
    private String plantNumber;

    private String revision;
    private String description;

    @Valid
    @NotEmpty(message = "BOM must have at least one component item")
    private List<BomItemUpdate> items;

    public String getPanelNumber() { return panelNumber; }
    public void setPanelNumber(String panelNumber) { this.panelNumber = panelNumber; }
    public String getPlantNumber() { return plantNumber; }
    public void setPlantNumber(String plantNumber) { this.plantNumber = plantNumber; }
    public String getRevision() { return revision; }
    public void setRevision(String revision) { this.revision = revision; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public List<BomItemUpdate> getItems() { return items; }
    public void setItems(List<BomItemUpdate> items) { this.items = items; }

    public static class BomItemUpdate {
        private Long id;

        @NotBlank(message = "Item number is required")
        private String itemNumber;

        @NotBlank(message = "Component number is required")
        private String componentNumber;

        @NotBlank(message = "Description is required")
        private String description;

        @NotNull(message = "Quantity is required")
        @DecimalMin(value = "0.0", inclusive = false, message = "Quantity must be greater than zero")
        private BigDecimal quantity;

        @NotBlank(message = "Unit is required")
        private String unit;

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public String getItemNumber() { return itemNumber; }
        public void setItemNumber(String itemNumber) { this.itemNumber = itemNumber; }
        public String getComponentNumber() { return componentNumber; }
        public void setComponentNumber(String componentNumber) { this.componentNumber = componentNumber; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public BigDecimal getQuantity() { return quantity; }
        public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
        public String getUnit() { return unit; }
        public void setUnit(String unit) { this.unit = unit; }
    }
}
