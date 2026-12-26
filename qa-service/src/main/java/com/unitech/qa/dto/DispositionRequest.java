package com.unitech.qa.dto;

import jakarta.validation.constraints.NotBlank;

public class DispositionRequest {

    @NotBlank(message = "Disposition is required (REWORK, SCRAP, HOLD, USE_AS_IS)")
    private String disposition;

    private String status;
    private String actionRemarks;

    public String getDisposition() { return disposition; }
    public void setDisposition(String disposition) { this.disposition = disposition; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getActionRemarks() { return actionRemarks; }
    public void setActionRemarks(String actionRemarks) { this.actionRemarks = actionRemarks; }
}
