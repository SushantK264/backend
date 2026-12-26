package com.unitech.masterdata.controller;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.unitech.masterdata.dto.BomItemResponse;
import com.unitech.masterdata.dto.BomPreviewResponse;
import com.unitech.masterdata.dto.BomResponse;
import com.unitech.masterdata.dto.BomUpdateRequest;
import com.unitech.masterdata.dto.BomUploadRequest;
import com.unitech.masterdata.dto.StickerPrintRequest;
import com.unitech.masterdata.entity.PrinterConfiguration;
import com.unitech.masterdata.entity.StickerPrintHistory;
import com.unitech.masterdata.service.BomService;
import com.unitech.masterdata.service.StickerPrintService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/boms")
public class BomController {

    private final BomService bomService;
    private final StickerPrintService stickerPrintService;

    public BomController(BomService bomService) {
        this(bomService, null);
    }

    @Autowired
    public BomController(BomService bomService, StickerPrintService stickerPrintService) {
        this.bomService = bomService;
        this.stickerPrintService = stickerPrintService;
    }

    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BomPreviewResponse> previewBom(
            @Valid @ModelAttribute BomUploadRequest request,
            @RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(bomService.previewBom(request, file));
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BomResponse> uploadBom(
            @Valid @ModelAttribute BomUploadRequest request,
            @RequestPart("file") MultipartFile file,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "MASTER_ADMIN";
        return ResponseEntity.status(HttpStatus.CREATED).body(bomService.uploadBom(request, file, actor));
    }

    @GetMapping
    public ResponseEntity<List<BomResponse>> getAllBoms() {
        return ResponseEntity.ok(bomService.getAllBoms());
    }

    @GetMapping("/{id}")
    public ResponseEntity<BomResponse> getBomById(@PathVariable Long id) {
        return ResponseEntity.ok(bomService.getBomById(id));
    }

    @GetMapping("/number/{bomNumber}")
    public ResponseEntity<BomResponse> getBomByNumber(@PathVariable String bomNumber) {
        return ResponseEntity.ok(bomService.getBomByNumber(bomNumber));
    }

    @GetMapping("/panel/{panelNumber}")
    public ResponseEntity<List<BomResponse>> getBomsByPanelNumber(@PathVariable String panelNumber) {
        return ResponseEntity.ok(bomService.getBomsByPanelNumber(panelNumber));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<BomResponse> updateBomStatus(
            @PathVariable Long id,
            @RequestParam String status,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "MASTER_ADMIN";
        return ResponseEntity.ok(bomService.updateBomStatus(id, status, actor));
    }

    @PutMapping("/{id}")
    public ResponseEntity<BomResponse> updateBom(
            @PathVariable Long id,
            @Valid @RequestBody BomUpdateRequest request,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "MASTER_ADMIN";
        return ResponseEntity.ok(bomService.updateBom(id, request, actor));
    }

    @PutMapping("/{id}/qr-modes")
    public ResponseEntity<BomResponse> configureQrModes(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "MASTER_ADMIN";
        return ResponseEntity.ok(bomService.configureQrModes(id, body, actor));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBom(
            @PathVariable Long id,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "MASTER_ADMIN";
        bomService.deleteBom(id, actor);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/items/qr/{qrCodeId}")
    public ResponseEntity<BomItemResponse> getBomItemByQrCodeId(@PathVariable String qrCodeId) {
        return ResponseEntity.ok(bomService.getBomItemByQrCodeId(qrCodeId));
    }

    @GetMapping("/qr-image")
    public ResponseEntity<Map<String, String>> renderQrImage(@RequestParam String text) {
        return ResponseEntity.ok(Map.of(
                "text", text.trim(),
                "qrCodeBase64", bomService.generateQrImage(text)
        ));
    }

    @PostMapping("/stickers/print-log")
    public ResponseEntity<List<StickerPrintHistory>> recordStickerPrint(
            @Valid @RequestBody StickerPrintRequest request,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "SYSTEM";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(stickerPrintService.recordPrint(request, actor));
    }

    @GetMapping("/{id}/sticker-history")
    public ResponseEntity<List<StickerPrintHistory>> getStickerHistoryByBom(@PathVariable Long id) {
        return ResponseEntity.ok(stickerPrintService.getHistoryByBom(id));
    }

    @GetMapping("/{id}/sticker-counts")
    public ResponseEntity<Map<String, Long>> getStickerCountsByBom(@PathVariable Long id) {
        return ResponseEntity.ok(stickerPrintService.getPrintCountsByBom(id));
    }

    @GetMapping("/{id}/stickers/pdf")
    public ResponseEntity<byte[]> downloadStickersPdf(@PathVariable Long id) {
        byte[] pdfBytes = stickerPrintService.generateStickersPdf(id);
        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"stickers-bom-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }

    @GetMapping("/printer-status")
    public ResponseEntity<StickerPrintService.ConnectedPrinterInfo> getPrinterStatus() {
        return ResponseEntity.ok(stickerPrintService.getPrinterStatus());
    }

    @PostMapping("/{id}/stickers/smart-print")
    public ResponseEntity<Map<String, Object>> smartPrintBomStickers(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> body,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "SYSTEM";
        String requestNumber = body != null && body.get("requestNumber") != null
                ? String.valueOf(body.get("requestNumber"))
                : null;
        return ResponseEntity.ok(stickerPrintService.smartPrintBomStickers(id, requestNumber, actor));
    }

    @PostMapping("/stickers/smart-print-custom")
    public ResponseEntity<Map<String, Object>> smartPrintCustomSticker(
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "SYSTEM";
        return ResponseEntity.ok(stickerPrintService.smartPrintCustomSticker(body, actor));
    }

    @GetMapping("/stickers/history")
    public ResponseEntity<List<StickerPrintHistory>> getStickerHistoryByQr(@RequestParam String qrCodeId) {
        return ResponseEntity.ok(stickerPrintService.getHistoryByQr(qrCodeId));
    }

    @GetMapping("/printer-config")
    public ResponseEntity<PrinterConfiguration> getPrinterConfig() {
        return ResponseEntity.ok(stickerPrintService.getOrCreatePrinterConfig());
    }

    @PutMapping("/printer-config")
    public ResponseEntity<PrinterConfiguration> updatePrinterConfig(
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "SYSTEM";
        return ResponseEntity.ok(stickerPrintService.updatePrinterConfig(body, actor));
    }
}
