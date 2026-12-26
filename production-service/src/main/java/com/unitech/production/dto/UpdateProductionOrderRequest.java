package com.unitech.production.dto;

public class UpdateProductionOrderRequest {

    private String panelNumber;
    private String bomRevision;
    private String assignedOperator;
    private String remarks;

    public String getPanelNumber() { return panelNumber; }
    public void setPanelNumber(String panelNumber) { this.panelNumber = panelNumber; }
    public String getBomRevision() { return bomRevision; }
    public void setBomRevision(String bomRevision) { this.bomRevision = bomRevision; }
    public String getAssignedOperator() { return assignedOperator; }
    public void setAssignedOperator(String assignedOperator) { this.assignedOperator = assignedOperator; }
    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
}
