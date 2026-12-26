package com.unitech.traceability.dto;

import jakarta.validation.constraints.NotBlank;

public class ReplacementRequest {

    private Long genealogyLinkId;

    @NotBlank(message = "Original Child Part ID is required")
    private String originalChildPartId;

    @NotBlank(message = "Replacement Child Part ID is required")
    private String replacementChildPartId;

    private String replacementComponentId;

    private String replacementDate;

    @NotBlank(message = "Replacement Reason is required")
    private String replacementReason;

    private String replacedBy;

    @NotBlank(message = "Service / Replacement Reference is required")
    private String serviceReference;

    public Long getGenealogyLinkId() { return genealogyLinkId; }
    public void setGenealogyLinkId(Long genealogyLinkId) { this.genealogyLinkId = genealogyLinkId; }
    public String getOriginalChildPartId() { return originalChildPartId; }
    public void setOriginalChildPartId(String originalChildPartId) { this.originalChildPartId = originalChildPartId; }
    public String getReplacementChildPartId() { return replacementChildPartId; }
    public void setReplacementChildPartId(String replacementChildPartId) { this.replacementChildPartId = replacementChildPartId; }
    public String getReplacementComponentId() { return replacementComponentId; }
    public void setReplacementComponentId(String replacementComponentId) { this.replacementComponentId = replacementComponentId; }
    public String getReplacementDate() { return replacementDate; }
    public void setReplacementDate(String replacementDate) { this.replacementDate = replacementDate; }
    public String getReplacementReason() { return replacementReason; }
    public void setReplacementReason(String replacementReason) { this.replacementReason = replacementReason; }
    public String getReplacedBy() { return replacedBy; }
    public void setReplacedBy(String replacedBy) { this.replacedBy = replacedBy; }
    public String getServiceReference() { return serviceReference; }
    public void setServiceReference(String serviceReference) { this.serviceReference = serviceReference; }
}
