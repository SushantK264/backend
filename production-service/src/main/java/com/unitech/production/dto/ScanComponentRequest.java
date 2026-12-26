package com.unitech.production.dto;

import jakarta.validation.constraints.NotBlank;

public class ScanComponentRequest {

    @NotBlank(message = "QR Code / Child Part ID is required")
    private String qrCodeId;

    private Long stationId;

    private String stationName;

    private String method; // QR_SCAN or MANUAL_ENTRY

    private String idempotencyKey;

    public String getQrCodeId() { return qrCodeId; }
    public void setQrCodeId(String qrCodeId) { this.qrCodeId = qrCodeId; }
    public Long getStationId() { return stationId; }
    public void setStationId(Long stationId) { this.stationId = stationId; }
    public String getStationName() { return stationName; }
    public void setStationName(String stationName) { this.stationName = stationName; }
    public String getMethod() { return method; }
    public void setMethod(String method) { this.method = method; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
}
