package com.unitech.production.dto;

import jakarta.validation.constraints.NotBlank;

public class ReasonRequest {

    @NotBlank(message = "Reason is required")
    private String reason;

    private String targetStatus;

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getTargetStatus() { return targetStatus; }
    public void setTargetStatus(String targetStatus) { this.targetStatus = targetStatus; }
}
