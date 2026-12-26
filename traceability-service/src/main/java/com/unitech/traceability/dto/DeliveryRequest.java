package com.unitech.traceability.dto;

import jakarta.validation.constraints.NotBlank;

public class DeliveryRequest {

    @NotBlank(message = "Customer Name is required")
    private String customerName;

    @NotBlank(message = "Delivery Reference Number is required")
    private String deliveryReferenceNumber;

    private String deliveryDate; // ISO timestamp or YYYY-MM-DD

    private String deliveryStatus; // DELIVERED (default)

    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }
    public String getDeliveryReferenceNumber() { return deliveryReferenceNumber; }
    public void setDeliveryReferenceNumber(String deliveryReferenceNumber) { this.deliveryReferenceNumber = deliveryReferenceNumber; }
    public String getDeliveryDate() { return deliveryDate; }
    public void setDeliveryDate(String deliveryDate) { this.deliveryDate = deliveryDate; }
    public String getDeliveryStatus() { return deliveryStatus; }
    public void setDeliveryStatus(String deliveryStatus) { this.deliveryStatus = deliveryStatus; }
}
