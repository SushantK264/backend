package com.unitech.production.dto;

import java.util.List;
import java.util.Map;

public class StationAllocationRequest {

    private boolean autoDistribute = false;
    private List<LineAllocation> lineAllocations;
    private List<ComponentAllocation> componentAllocations;
    private Map<Long, String> stationOperators;

    public boolean isAutoDistribute() { return autoDistribute; }
    public void setAutoDistribute(boolean autoDistribute) { this.autoDistribute = autoDistribute; }
    public List<LineAllocation> getLineAllocations() { return lineAllocations; }
    public void setLineAllocations(List<LineAllocation> lineAllocations) { this.lineAllocations = lineAllocations; }
    public List<ComponentAllocation> getComponentAllocations() { return componentAllocations; }
    public void setComponentAllocations(List<ComponentAllocation> componentAllocations) { this.componentAllocations = componentAllocations; }
    public Map<Long, String> getStationOperators() { return stationOperators; }
    public void setStationOperators(Map<Long, String> stationOperators) { this.stationOperators = stationOperators; }

    public static class LineAllocation {
        private Long lineId;
        private Long stationId;

        public Long getLineId() { return lineId; }
        public void setLineId(Long lineId) { this.lineId = lineId; }
        public Long getStationId() { return stationId; }
        public void setStationId(Long stationId) { this.stationId = stationId; }
    }

    public static class ComponentAllocation {
        private String componentNumber;
        private Long stationId;

        public String getComponentNumber() { return componentNumber; }
        public void setComponentNumber(String componentNumber) { this.componentNumber = componentNumber; }
        public Long getStationId() { return stationId; }
        public void setStationId(Long stationId) { this.stationId = stationId; }
    }
}
