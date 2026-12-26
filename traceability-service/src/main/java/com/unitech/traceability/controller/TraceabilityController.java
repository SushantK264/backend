package com.unitech.traceability.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.unitech.traceability.dto.CreateFinishedProductRequest;
import com.unitech.traceability.dto.DeliveryRequest;
import com.unitech.traceability.dto.ReplacementRequest;
import com.unitech.traceability.entity.EnterpriseAuditEvent;
import com.unitech.traceability.service.TraceabilityService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/traceability")
public class TraceabilityController {

    private final TraceabilityService traceabilityService;

    public TraceabilityController(TraceabilityService traceabilityService) {
        this.traceabilityService = traceabilityService;
    }

    @PostMapping("/products")
    public ResponseEntity<Map<String, Object>> createFinishedProduct(
            @Valid @RequestBody CreateFinishedProductRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(traceabilityService.createFinishedProduct(request, authentication.getName()));
    }

    @GetMapping("/products")
    public ResponseEntity<List<Map<String, Object>>> getAllFinishedProducts() {
        return ResponseEntity.ok(traceabilityService.getAllFinishedProducts());
    }

    @GetMapping("/products/{productUid}")
    public ResponseEntity<Map<String, Object>> getByProductUid(@PathVariable String productUid) {
        return ResponseEntity.ok(traceabilityService.getByProductUid(productUid));
    }

    @PostMapping("/products/{productUid}/deliver")
    public ResponseEntity<Map<String, Object>> deliverProduct(
            @PathVariable String productUid,
            @Valid @RequestBody DeliveryRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(traceabilityService.recordDelivery(productUid, request, authentication.getName()));
    }

    @PostMapping("/products/{productUid}/replacements")
    public ResponseEntity<Map<String, Object>> recordReplacement(
            @PathVariable String productUid,
            @Valid @RequestBody ReplacementRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(traceabilityService.recordReplacement(productUid, request, authentication.getName()));
    }

    @GetMapping("/qr/{mainQrId}")
    public ResponseEntity<Map<String, Object>> lookupByMainQrId(
            @PathVariable String mainQrId,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "SYSTEM";
        return ResponseEntity.ok(traceabilityService.lookupByMainQrId(mainQrId, actor));
    }

    @GetMapping("/lookup")
    public ResponseEntity<Map<String, Object>> lookupSmartGet(
            @RequestParam("q") String q,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "SYSTEM";
        return ResponseEntity.ok(traceabilityService.lookupSmart(q, actor));
    }

    @PostMapping("/lookup")
    public ResponseEntity<Map<String, Object>> lookupSmartPost(
            @RequestBody Map<String, String> body,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "SYSTEM";
        String query = body != null ? body.get("query") : null;
        return ResponseEntity.ok(traceabilityService.lookupSmart(query, actor));
    }

    @GetMapping("/panels/{panelNumber}")
    public ResponseEntity<List<Map<String, Object>>> getByPanelNumber(@PathVariable String panelNumber) {
        return ResponseEntity.ok(traceabilityService.getByPanelNumber(panelNumber));
    }

    @GetMapping("/public/qr/{mainQrId}/report.pdf")
    public ResponseEntity<byte[]> downloadPublicPdfByQr(@PathVariable String mainQrId) {
        TraceabilityService.PublicPdfReport report = traceabilityService.generatePublicPdfByQrId(mainQrId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + report.filename() + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(report.pdfBytes());
    }

    @GetMapping("/products/{productUid}/report")
    public ResponseEntity<byte[]> downloadPdfReport(@PathVariable String productUid) {
        byte[] pdfBytes = traceabilityService.generatePdfReport(productUid);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"traceability-" + productUid + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }

    @GetMapping("/products/{productUid}/sticker-pdf")
    public ResponseEntity<byte[]> downloadFinalStickerPdf(@PathVariable String productUid) {
        byte[] pdfBytes = traceabilityService.generateFinalStickerPdf(productUid);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"final-sticker-" + productUid + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }

    @GetMapping("/products/{productUid}/report/excel")
    public ResponseEntity<byte[]> downloadExcelReport(@PathVariable String productUid) {
        byte[] xlsxBytes = traceabilityService.generateExcelReport(productUid);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"traceability-" + productUid + ".xlsx\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(xlsxBytes);
    }

    @GetMapping("/reports/summary")
    public ResponseEntity<Map<String, Object>> getSummary() {
        return ResponseEntity.ok(traceabilityService.getSummary());
    }

    @PostMapping("/audit-logs")
    public ResponseEntity<EnterpriseAuditEvent> postAuditLog(
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "SYSTEM";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(traceabilityService.recordAuditLog(body, actor));
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<List<EnterpriseAuditEvent>> getAuditLogs(
            @RequestParam(required = false) String requestNumber,
            @RequestParam(required = false) String serialNumber,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String action) {
        return ResponseEntity.ok(traceabilityService.queryAuditLogs(requestNumber, serialNumber, department, action));
    }
}
