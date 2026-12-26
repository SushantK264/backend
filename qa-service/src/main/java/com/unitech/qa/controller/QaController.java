package com.unitech.qa.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.unitech.qa.dto.DispositionRequest;
import com.unitech.qa.dto.InspectionRequest;
import com.unitech.qa.entity.NonConformance;
import com.unitech.qa.entity.QaInspection;
import com.unitech.qa.service.QaService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/qa")
public class QaController {

    private final QaService qaService;

    public QaController(QaService qaService) {
        this.qaService = qaService;
    }

    @PostMapping("/orders/{orderId}/start")
    public ResponseEntity<QaInspection> startOrResumeInspection(
            @PathVariable Long orderId,
            Authentication authentication) {
        return ResponseEntity.ok(qaService.startOrResumeInspection(orderId, authentication.getName()));
    }

    @PatchMapping("/inspections/{id}/items/{itemId}")
    public ResponseEntity<QaInspection> updateInspectionItem(
            @PathVariable Long id,
            @PathVariable Long itemId,
            @RequestBody Map<String, String> body,
            Authentication authentication) {
        return ResponseEntity.ok(qaService.updateInspectionItem(
                id, itemId, body.get("result"), body.get("rejectionReason"), authentication.getName()));
    }

    @PostMapping("/inspections/{id}/verify-all")
    public ResponseEntity<QaInspection> verifyAllItems(
            @PathVariable Long id,
            @RequestParam(defaultValue = "true") boolean verified,
            Authentication authentication) {
        return ResponseEntity.ok(qaService.verifyAllItems(id, verified, authentication.getName()));
    }

    @PostMapping("/inspections/{id}/approve")
    public ResponseEntity<QaInspection> submitFinalApproval(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body,
            Authentication authentication) {
        String remarks = body != null ? body.get("remarks") : null;
        return ResponseEntity.ok(qaService.submitFinalApproval(id, remarks, authentication.getName()));
    }

    @PostMapping("/inspections/{id}/reject")
    public ResponseEntity<Map<String, Object>> submitRejection(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication authentication) {
        return ResponseEntity.ok(qaService.submitRejection(
                id,
                body.get("defectCode"),
                body.get("reason"),
                body.get("severity"),
                body.get("disposition"),
                authentication.getName()));
    }

    @PostMapping("/inspections")
    public ResponseEntity<Map<String, Object>> createInspection(
            @Valid @RequestBody InspectionRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(qaService.recordInspection(request, authentication.getName()));
    }

    @GetMapping("/inspections")
    public ResponseEntity<List<QaInspection>> getAllInspections() {
        return ResponseEntity.ok(qaService.getAllInspections());
    }

    @GetMapping("/inspections/{id}")
    public ResponseEntity<QaInspection> getInspectionById(@PathVariable Long id) {
        return ResponseEntity.ok(qaService.getInspectionById(id));
    }

    @GetMapping("/orders/{orderId}/inspections")
    public ResponseEntity<List<QaInspection>> getOrderInspections(@PathVariable Long orderId) {
        return ResponseEntity.ok(qaService.getOrderInspections(orderId));
    }

    @PostMapping("/inspections/{id}/reinspect")
    public ResponseEntity<Map<String, Object>> reinspect(
            @PathVariable Long id,
            @Valid @RequestBody InspectionRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(qaService.reinspect(id, request, authentication.getName()));
    }

    @GetMapping("/non-conformances")
    public ResponseEntity<List<NonConformance>> getAllNonConformances() {
        return ResponseEntity.ok(qaService.getAllNonConformances());
    }

    @PostMapping("/non-conformances/{id}/disposition")
    public ResponseEntity<NonConformance> updateDisposition(
            @PathVariable Long id,
            @Valid @RequestBody DispositionRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(qaService.updateDisposition(id, request, authentication.getName()));
    }

    @GetMapping("/reports/summary")
    public ResponseEntity<Map<String, Object>> getSummary() {
        return ResponseEntity.ok(qaService.getQaSummary());
    }
}
