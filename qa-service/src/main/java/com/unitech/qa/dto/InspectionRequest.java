package com.unitech.qa.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class InspectionRequest {

    @NotNull(message = "Production order ID is required")
    private Long productionOrderId;

    @NotBlank(message = "Result is required (PASS or FAIL)")
    private String result;

    private String disposition;
    private String remarks;

    @Valid
    private List<ChecklistItemDto> items;

    private NonConformanceInput nonConformance;

    public Long getProductionOrderId() { return productionOrderId; }
    public void setProductionOrderId(Long productionOrderId) { this.productionOrderId = productionOrderId; }
    public String getResult() { return result; }
    public void setResult(String result) { this.result = result; }
    public String getDisposition() { return disposition; }
    public void setDisposition(String disposition) { this.disposition = disposition; }
    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
    public List<ChecklistItemDto> getItems() { return items; }
    public void setItems(List<ChecklistItemDto> items) { this.items = items; }
    public NonConformanceInput getNonConformance() { return nonConformance; }
    public void setNonConformance(NonConformanceInput nonConformance) { this.nonConformance = nonConformance; }

    public static class ChecklistItemDto {
        @NotBlank(message = "Check code is required")
        private String checkCode;
        @NotBlank(message = "Check name is required")
        private String checkName;
        private String specification;
        private String measuredValue;
        private String unit;
        @NotBlank(message = "Item result is required")
        private String result;
        private String remarks;

        public String getCheckCode() { return checkCode; }
        public void setCheckCode(String checkCode) { this.checkCode = checkCode; }
        public String getCheckName() { return checkName; }
        public void setCheckName(String checkName) { this.checkName = checkName; }
        public String getSpecification() { return specification; }
        public void setSpecification(String specification) { this.specification = specification; }
        public String getMeasuredValue() { return measuredValue; }
        public void setMeasuredValue(String measuredValue) { this.measuredValue = measuredValue; }
        public String getUnit() { return unit; }
        public void setUnit(String unit) { this.unit = unit; }
        public String getResult() { return result; }
        public void setResult(String result) { this.result = result; }
        public String getRemarks() { return remarks; }
        public void setRemarks(String remarks) { this.remarks = remarks; }
    }

    public static class NonConformanceInput {
        private String defectCode;
        private String description;
        private String severity;
        private String disposition;

        public String getDefectCode() { return defectCode; }
        public void setDefectCode(String defectCode) { this.defectCode = defectCode; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public String getSeverity() { return severity; }
        public void setSeverity(String severity) { this.severity = severity; }
        public String getDisposition() { return disposition; }
        public void setDisposition(String disposition) { this.disposition = disposition; }
    }
}
