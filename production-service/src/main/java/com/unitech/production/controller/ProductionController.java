package com.unitech.production.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.unitech.production.dto.CreateProductionOrderRequest;
import com.unitech.production.dto.ReasonRequest;
import com.unitech.production.dto.ScanComponentRequest;
import com.unitech.production.dto.StationAllocationRequest;
import com.unitech.production.dto.StationRequest;
import com.unitech.production.dto.UpdateProductionOrderRequest;
import com.unitech.production.entity.ComponentAssignment;
import com.unitech.production.entity.ProductionEvent;
import com.unitech.production.entity.ProductionOrder;
import com.unitech.production.entity.Station;
import com.unitech.production.service.ProductionService;
import com.unitech.production.service.StationService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/production")
public class ProductionController {

    private final ProductionService productionService;
    private final StationService stationService;

    public ProductionController(ProductionService productionService, StationService stationService) {
        this.productionService = productionService;
        this.stationService = stationService;
    }

    @GetMapping("/stations")
    public ResponseEntity<List<Station>> getStations(
            @RequestParam(defaultValue = "false") boolean activeOnly) {
        return ResponseEntity.ok(stationService.getStations(activeOnly));
    }

    @PostMapping("/stations")
    public ResponseEntity<Station> createStation(
            @Valid @RequestBody StationRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(stationService.createStation(request, authentication.getName()));
    }

    @PutMapping("/stations/{id}")
    public ResponseEntity<Station> updateStation(
            @PathVariable Long id,
            @Valid @RequestBody StationRequest request) {
        return ResponseEntity.ok(stationService.updateStation(id, request));
    }

    @DeleteMapping("/stations/{id}")
    public ResponseEntity<Void> deleteStation(@PathVariable Long id) {
        stationService.deleteStation(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/stations/usage")
    public ResponseEntity<java.util.Set<Long>> getUsedStationIds() {
        return ResponseEntity.ok(stationService.getUsedStationIds());
    }

    @PostMapping("/orders")
    public ResponseEntity<ProductionOrder> createOrder(
            @RequestBody CreateProductionOrderRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productionService.createOrder(request, authentication.getName()));
    }

    @GetMapping("/orders")
    public ResponseEntity<List<ProductionOrder>> getOrders(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String panelNumber,
            @RequestParam(required = false) String bomNumber) {
        return ResponseEntity.ok(productionService.getOrders(status, panelNumber, bomNumber));
    }

    @GetMapping("/orders/active-lock")
    public ResponseEntity<Map<String, Object>> getActiveRequestLock() {
        return ResponseEntity.ok(productionService.getActiveRequestLock());
    }

    @GetMapping("/orders/{id}")
    public ResponseEntity<ProductionOrder> getOrderById(@PathVariable Long id) {
        return ResponseEntity.ok(productionService.getOrderById(id));
    }

    @GetMapping("/orders/bom/{bomId}")
    public ResponseEntity<List<ProductionOrder>> getOrdersByBomId(@PathVariable Long bomId) {
        return ResponseEntity.ok(productionService.getOrdersByBomId(bomId));
    }

    @PutMapping("/orders/{id}")
    public ResponseEntity<ProductionOrder> updateOrder(
            @PathVariable Long id,
            @RequestBody UpdateProductionOrderRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(productionService.updateOrder(id, request, authentication.getName()));
    }

    @DeleteMapping("/orders/{id}")
    public ResponseEntity<Void> deleteOrder(
            @PathVariable Long id,
            Authentication authentication) {
        Long bomId = productionService.deleteOrder(id, authentication.getName());
        productionService.cleanupUnusedBom(bomId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/orders/{id}/send-to-store")
    public ResponseEntity<ProductionOrder> sendToStore(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body,
            Authentication authentication) {
        String remarks = body != null ? body.get("remarks") : null;
        return ResponseEntity.ok(productionService.sendToStore(id, remarks, authentication.getName()));
    }

    @PutMapping("/orders/{id}/qr-modes")
    public ResponseEntity<ProductionOrder> configureQrModes(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        return ResponseEntity.ok(productionService.configureOrderQrModes(id, body, authentication.getName()));
    }

    @PutMapping("/orders/{id}/allocations")
    public ResponseEntity<ProductionOrder> allocateStations(
            @PathVariable Long id,
            @RequestBody StationAllocationRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(productionService.allocateStations(id, request, authentication.getName()));
    }

    @PutMapping("/orders/{id}/stations/{stationId}/operator")
    public ResponseEntity<ProductionOrder> assignStationOperator(
            @PathVariable Long id,
            @PathVariable Long stationId,
            @RequestBody Map<String, String> body,
            Authentication authentication) {
        return ResponseEntity.ok(productionService.assignStationOperator(
                id, stationId, body.get("operatorName"), authentication.getName()));
    }

    @PostMapping("/orders/{id}/validate-part")
    public ResponseEntity<Map<String, Object>> validatePartForStation(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body) {
        String qr = body.get("qrCodeId") != null ? String.valueOf(body.get("qrCodeId")) : "";
        Long stationId = body.get("stationId") != null ? Long.valueOf(String.valueOf(body.get("stationId"))) : null;
        return ResponseEntity.ok(productionService.validatePartForStation(id, qr, stationId));
    }

    @PostMapping("/orders/{id}/stations/{stationId}/complete")
    public ResponseEntity<ProductionOrder> completeStation(
            @PathVariable Long id,
            @PathVariable Long stationId,
            Authentication authentication) {
        return ResponseEntity.ok(productionService.completeStation(id, stationId, authentication.getName()));
    }

    @PostMapping("/orders/{id}/release")
    public ResponseEntity<ProductionOrder> releaseOrder(
            @PathVariable Long id,
            Authentication authentication) {
        return ResponseEntity.ok(productionService.releaseOrder(id, authentication.getName()));
    }

    @PostMapping("/orders/{id}/start")
    public ResponseEntity<ProductionOrder> startOrder(
            @PathVariable Long id,
            Authentication authentication) {
        return ResponseEntity.ok(productionService.startOrder(id, authentication.getName()));
    }

    @PostMapping("/orders/{id}/store-complete")
    public ResponseEntity<ProductionOrder> markStoreCompleted(
            @PathVariable Long id,
            @RequestParam(required = false) String requestNumber,
            Authentication authentication) {
        return ResponseEntity.ok(productionService.markStoreCompleted(id, requestNumber, authentication.getName()));
    }

    @PostMapping("/orders/{id}/receive-material")
    public ResponseEntity<ProductionOrder> receiveMaterial(
            @PathVariable Long id,
            Authentication authentication) {
        return ResponseEntity.ok(productionService.receiveMaterial(id, authentication.getName()));
    }

    @PostMapping("/orders/{id}/scan")
    public ResponseEntity<ComponentAssignment> scanComponent(
            @PathVariable Long id,
            @Valid @RequestBody ScanComponentRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(productionService.scanComponent(id, request, authentication.getName()));
    }

    @DeleteMapping("/orders/{id}/lines/{lineId}/scan")
    public ResponseEntity<ProductionOrder> undoLineScan(
            @PathVariable Long id,
            @PathVariable Long lineId,
            Authentication authentication) {
        return ResponseEntity.ok(productionService.undoLineScan(id, lineId, authentication.getName()));
    }

    @PostMapping("/orders/{id}/exception")
    public ResponseEntity<ProductionOrder> approveException(
            @PathVariable Long id,
            @Valid @RequestBody ReasonRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(productionService.approveException(id, request, authentication.getName()));
    }

    @PostMapping("/orders/{id}/complete")
    public ResponseEntity<ProductionOrder> completeOrder(
            @PathVariable Long id,
            Authentication authentication) {
        return ResponseEntity.ok(productionService.completeOrder(id, authentication.getName()));
    }

    @PostMapping("/orders/{id}/reopen")
    public ResponseEntity<ProductionOrder> reopenOrder(
            @PathVariable Long id,
            @Valid @RequestBody ReasonRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(productionService.reopenOrder(id, request, authentication.getName()));
    }

    @PatchMapping("/orders/{id}/qa-status")
    public ResponseEntity<ProductionOrder> updateQaStatus(
            @PathVariable Long id,
            @RequestParam String status,
            @RequestParam(required = false) String remarks,
            Authentication authentication) {
        return ResponseEntity.ok(productionService.updateQaStatus(id, status, remarks, authentication.getName()));
    }

    @GetMapping("/orders/{id}/components")
    public ResponseEntity<List<ComponentAssignment>> getOrderComponents(@PathVariable Long id) {
        return ResponseEntity.ok(productionService.getOrderComponents(id));
    }

    @GetMapping("/orders/{id}/events")
    public ResponseEntity<List<ProductionEvent>> getOrderEvents(@PathVariable Long id) {
        return ResponseEntity.ok(productionService.getOrderEvents(id));
    }

    @GetMapping("/reports/summary")
    public ResponseEntity<Map<String, Object>> getSummary() {
        return ResponseEntity.ok(productionService.getProductionSummary());
    }
}
