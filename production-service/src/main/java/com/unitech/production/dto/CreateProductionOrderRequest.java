package com.unitech.production.dto;

import java.math.BigDecimal;

public class CreateProductionOrderRequest {

    private String orderNumber;
    private Long bomId;
    private String bomNumber;
    private String panelNumber;
    private BigDecimal plannedQty;
    private String assignedOperator;
    private Boolean releaseImmediately;
    private Boolean requestFromStore;
    private Boolean autoRequest;

    public String getOrderNumber() { return orderNumber; }
    public void setOrderNumber(String orderNumber) { this.orderNumber = orderNumber; }
    public Long getBomId() { return bomId; }
    public void setBomId(Long bomId) { this.bomId = bomId; }
    public String getBomNumber() { return bomNumber; }
    public void setBomNumber(String bomNumber) { this.bomNumber = bomNumber; }
    public String getPanelNumber() { return panelNumber; }
    public void setPanelNumber(String panelNumber) { this.panelNumber = panelNumber; }
    public BigDecimal getPlannedQty() { return plannedQty; }
    public void setPlannedQty(BigDecimal plannedQty) { this.plannedQty = plannedQty; }
    public String getAssignedOperator() { return assignedOperator; }
    public void setAssignedOperator(String assignedOperator) { this.assignedOperator = assignedOperator; }
    public Boolean getReleaseImmediately() { return releaseImmediately; }
    public void setReleaseImmediately(Boolean releaseImmediately) { this.releaseImmediately = releaseImmediately; }
    public Boolean getRequestFromStore() { return requestFromStore; }
    public void setRequestFromStore(Boolean requestFromStore) { this.requestFromStore = requestFromStore; }
    public Boolean getAutoRequest() { return autoRequest; }
    public void setAutoRequest(Boolean autoRequest) { this.autoRequest = autoRequest; }
}
