
package com.unitech.masterdata.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class ComponentRequest {

    @NotBlank(message = "Component number is required")
    private String componentNumber;

    @NotBlank(message = "Component description is required")
    private String description;

    @NotBlank(message = "Unit is required")
    @Size(max = 20)
    private String unit;

    public String getComponentNumber() {
        return componentNumber;
    }

    public void setComponentNumber(String componentNumber) {
        this.componentNumber = componentNumber;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }
}
