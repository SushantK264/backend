package com.unitech.production.dto;

import jakarta.validation.constraints.NotBlank;

public class StationRequest {

    @NotBlank(message = "Station code is required")
    private String stationCode;

    @NotBlank(message = "Station name is required")
    private String stationName;

    private Integer sequenceOrder;
    private Boolean active;

    public String getStationCode() { return stationCode; }
    public void setStationCode(String stationCode) { this.stationCode = stationCode; }
    public String getStationName() { return stationName; }
    public void setStationName(String stationName) { this.stationName = stationName; }
    public Integer getSequenceOrder() { return sequenceOrder; }
    public void setSequenceOrder(Integer sequenceOrder) { this.sequenceOrder = sequenceOrder; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
}
