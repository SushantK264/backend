package com.unitech.store.controller;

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

import com.unitech.store.dto.IssueReversalRequest;
import com.unitech.store.dto.MaterialIssueRequest;
import com.unitech.store.dto.MaterialReceiptRequest;
import com.unitech.store.dto.StockAdjustmentRequest;
import com.unitech.store.dto.StockBalanceResponse;
import com.unitech.store.entity.MaterialIssue;
import com.unitech.store.entity.StockTransaction;
import com.unitech.store.entity.StoreMaterialRequest;
import com.unitech.store.service.StoreRequestService;
import com.unitech.store.service.StoreService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/store")
public class StoreController {

    private final StoreService storeService;
    private final StoreRequestService storeRequestService;

    public StoreController(StoreService storeService, StoreRequestService storeRequestService) {
        this.storeService = storeService;
        this.storeRequestService = storeRequestService;
    }

    @PostMapping("/receipts")
    public ResponseEntity<StockTransaction> receiveMaterial(
            @Valid @RequestBody MaterialReceiptRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(storeService.receiveMaterial(request, authentication.getName()));
    }

    @GetMapping("/stock")
    public ResponseEntity<List<StockBalanceResponse>> getStock(
            @RequestParam(required = false) String componentNumber,
            @RequestParam(required = false) String plant,
            @RequestParam(required = false) String batch,
            @RequestParam(defaultValue = "false") boolean lowStock) {
        return ResponseEntity.ok(storeService.queryStock(componentNumber, plant, batch, lowStock));
    }

    @GetMapping("/transactions")
    public ResponseEntity<List<StockTransaction>> getTransactions(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String componentNumber,
            @RequestParam(required = false) String referenceId) {
        return ResponseEntity.ok(storeService.getTransactions(type, componentNumber, referenceId));
    }

    @PostMapping("/issues")
    public ResponseEntity<MaterialIssue> issueMaterial(
            @Valid @RequestBody MaterialIssueRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(storeService.issueToProduction(request, authentication.getName()));
    }

    @GetMapping("/issues")
    public ResponseEntity<List<MaterialIssue>> getIssues(
            @RequestParam(required = false) Long orderId,
            @RequestParam(required = false) String componentNumber) {
        return ResponseEntity.ok(storeService.getAllIssues(orderId, componentNumber));
    }

    @GetMapping("/issues/{id}")
    public ResponseEntity<MaterialIssue> getIssueById(@PathVariable Long id) {
        return ResponseEntity.ok(storeService.getIssueById(id));
    }

    @GetMapping("/issues/order/{orderId}")
    public ResponseEntity<Map<String, Object>> getOrderIssues(@PathVariable Long orderId) {
        return ResponseEntity.ok(storeService.getOrderIssueSummary(orderId));
    }

    @PostMapping("/issues/{id}/reverse")
    public ResponseEntity<MaterialIssue> reverseIssue(
            @PathVariable Long id,
            @Valid @RequestBody IssueReversalRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(storeService.reverseIssue(id, request, authentication.getName()));
    }

    @PostMapping("/adjustments")
    public ResponseEntity<StockTransaction> adjustStock(
            @Valid @RequestBody StockAdjustmentRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(storeService.adjustStock(request, authentication.getName()));
    }

    @GetMapping("/reports/summary")
    public ResponseEntity<Map<String, Object>> getSummary() {
        return ResponseEntity.ok(storeService.getStoreSummary());
    }

    @PostMapping("/requests")
    public ResponseEntity<StoreMaterialRequest> createMaterialRequest(
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        Long orderId = body.get("productionOrderId") != null
                ? Long.valueOf(String.valueOf(body.get("productionOrderId")))
                : null;
        String remarks = body.get("remarks") != null ? String.valueOf(body.get("remarks")) : null;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(storeRequestService.createRequest(orderId, remarks, authentication.getName()));
    }

    @GetMapping("/requests")
    public ResponseEntity<List<StoreMaterialRequest>> getMaterialRequests(
            @RequestParam(required = false, defaultValue = "PENDING") String status) {
        return ResponseEntity.ok(storeRequestService.getRequests(status));
    }

    @GetMapping("/requests/{id}")
    public ResponseEntity<StoreMaterialRequest> getMaterialRequestById(@PathVariable Long id) {
        return ResponseEntity.ok(storeRequestService.getRequestById(id));
    }

    @PatchMapping("/requests/{id}/items/{itemId}")
    public ResponseEntity<StoreMaterialRequest> toggleRequestItem(
            @PathVariable Long id,
            @PathVariable Long itemId,
            @RequestParam boolean checked,
            Authentication authentication) {
        return ResponseEntity.ok(storeRequestService.toggleItemCheck(id, itemId, checked, authentication.getName()));
    }

    @PostMapping("/requests/{id}/check-all")
    public ResponseEntity<StoreMaterialRequest> checkAllRequestItems(
            @PathVariable Long id,
            @RequestParam(defaultValue = "true") boolean checked,
            Authentication authentication) {
        return ResponseEntity.ok(storeRequestService.checkAllItems(id, checked, authentication.getName()));
    }

    @PostMapping("/requests/{id}/verify-qr")
    public ResponseEntity<StoreMaterialRequest> verifyRequestQrItem(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication authentication) {
        return ResponseEntity.ok(storeRequestService.verifyQrItem(id, body.get("qrCodeId"), authentication.getName()));
    }

    @GetMapping("/requests/dashboard")
    public ResponseEntity<Map<String, Object>> getStoreDashboard() {
        return ResponseEntity.ok(storeRequestService.getStoreDashboardSummary());
    }

    @PostMapping("/requests/{id}/complete")
    public ResponseEntity<StoreMaterialRequest> completeMaterialRequest(
            @PathVariable Long id,
            Authentication authentication) {
        return ResponseEntity.ok(storeRequestService.completeRequest(id, authentication.getName()));
    }

    @PatchMapping("/requests/{id}/remarks")
    public ResponseEntity<StoreMaterialRequest> updateRequestRemarks(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication authentication) {
        return ResponseEntity.ok(storeRequestService.updateRemarks(id, body.get("remarks"), authentication.getName()));
    }

    @GetMapping("/requests/by-order/{orderId}")
    public ResponseEntity<StoreMaterialRequest> getMaterialRequestByOrderId(@PathVariable Long orderId) {
        return ResponseEntity.ok(storeRequestService.getRequestByOrderId(orderId));
    }

    @PutMapping("/requests/by-order/{orderId}")
    public ResponseEntity<StoreMaterialRequest> updateRequestFromProduction(
            @PathVariable Long orderId,
            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(storeRequestService.updateRequestFromProduction(
                orderId, body.get("panelNumber"), body.get("bomRevision"), body.get("remarks")));
    }

    @DeleteMapping("/requests/by-order/{orderId}")
    public ResponseEntity<Void> deleteRequestFromProduction(@PathVariable Long orderId) {
        storeRequestService.deleteRequestFromProduction(orderId);
        return ResponseEntity.noContent().build();
    }
}
