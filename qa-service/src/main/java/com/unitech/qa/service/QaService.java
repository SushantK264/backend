package com.unitech.qa.service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.unitech.qa.client.QaIntegrationClient;
import com.unitech.qa.client.QaIntegrationClient.OrderLineInfo;
import com.unitech.qa.client.QaIntegrationClient.ProductionOrderInfo;
import com.unitech.qa.dto.DispositionRequest;
import com.unitech.qa.dto.InspectionRequest;
import com.unitech.qa.dto.InspectionRequest.ChecklistItemDto;
import com.unitech.qa.dto.InspectionRequest.NonConformanceInput;
import com.unitech.qa.entity.NonConformance;
import com.unitech.qa.entity.QaInspection;
import com.unitech.qa.entity.QaInspectionItem;
import com.unitech.qa.exception.ApiException;
import com.unitech.qa.repository.NonConformanceRepository;
import com.unitech.qa.repository.QaInspectionRepository;

@Service
public class QaService {

    private static final Set<String> INSPECTABLE_ORDER_STATUSES = Set.of(
            "WAITING_FOR_QUALITY", "INSPECTION_IN_PROGRESS",
            "QA_PENDING", "QA_FAIL", "REJECTED", "REWORK", "HOLD", "REINSPECTION_PENDING");
    private static final Set<String> FAIL_DISPOSITIONS = Set.of("REWORK", "SCRAP", "HOLD");

    private final QaInspectionRepository inspectionRepository;
    private final NonConformanceRepository nonConformanceRepository;
    private final QaIntegrationClient integrationClient;

    public QaService(
            QaInspectionRepository inspectionRepository,
            NonConformanceRepository nonConformanceRepository,
            QaIntegrationClient integrationClient) {
        this.inspectionRepository = inspectionRepository;
        this.nonConformanceRepository = nonConformanceRepository;
        this.integrationClient = integrationClient;
    }

    @Transactional
    public QaInspection startOrResumeInspection(Long orderId, String actor) {
        List<QaInspection> existing = inspectionRepository.findByProductionOrderIdOrderByAttemptNumberAsc(orderId);
        for (QaInspection insp : existing) {
            if ("IN_PROGRESS".equals(insp.getStatus())) {
                return insp;
            }
        }

        ProductionOrderInfo order = integrationClient.getOrder(orderId);
        if (!INSPECTABLE_ORDER_STATUSES.contains(order.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_OPEN",
                    "Order " + order.orderNumber() + " is not ready for Quality Inspection (status: " + order.status() + ")");
        }

        QaInspection inspection = new QaInspection();
        inspection.setInspectionNumber("QA-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        inspection.setProductionOrderId(order.id());
        inspection.setOrderNumber(order.orderNumber());
        inspection.setProductNumber(order.productNumber());
        inspection.setPanelNumber(order.panelNumber());
        inspection.setPlantNumber(order.plantNumber());
        inspection.setBomNumber(order.bomNumber());
        inspection.setAttemptNumber(existing.size() + 1);
        inspection.setResult("PENDING");
        inspection.setStatus("IN_PROGRESS");
        inspection.setDisposition("PENDING");
        inspection.setInspectorId(actor);
        inspection.setRemarks("Inspection started by " + actor);
        if (!existing.isEmpty()) {
            inspection.setParentInspectionId(existing.get(existing.size() - 1).getId());
        }

        if (order.lines() != null) {
            for (OrderLineInfo line : order.lines()) {
                QaInspectionItem item = new QaInspectionItem();
                item.setCheckCode(line.itemNumber());
                item.setCheckName(line.description());
                item.setComponentNumber(line.componentNumber());
                item.setQrCodeId(line.qrCodeId());
                item.setStationName(line.stationName() != null ? line.stationName() : "General");
                item.setUsedByOperator(line.scannedBy());
                item.setScannedAt(line.scannedAt());
                item.setSpecification("Station: " + item.getStationName() + " | Qty: " + line.requiredQty() + " " + line.unit());
                item.setMeasuredValue(line.qrCodeId());
                item.setUnit(line.unit());
                item.setResult("PENDING");
                inspection.addItem(item);
            }
        }

        QaInspection saved = inspectionRepository.save(inspection);
        integrationClient.updateOrderQaStatus(order.id(), "INSPECTION_IN_PROGRESS",
                "Quality inspection " + saved.getInspectionNumber() + " started");
        integrationClient.emitAuditEvent("INSPECTION_STARTED", order.status(), "INSPECTION_IN_PROGRESS",
                order.orderNumber(), null, order.panelNumber(),
                "Started Quality Inspection " + saved.getInspectionNumber());
        return saved;
    }

    @Transactional
    public QaInspection updateInspectionItem(
            Long inspectionId, Long itemId, String targetStatus, String rejectionReason, String actor) {
        QaInspection insp = getInspectionById(inspectionId);
        if (!"IN_PROGRESS".equals(insp.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INSPECTION_LOCKED",
                    "Completed inspection cannot be edited.");
        }
        QaInspectionItem target = insp.getItems().stream()
                .filter(i -> i.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Inspection item not found: " + itemId));

        String norm = targetStatus != null ? targetStatus.trim().toUpperCase() : "";
        if (!Set.of("PENDING", "VERIFIED", "FAILED", "PASS", "FAIL").contains(norm)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Item status must be PENDING, VERIFIED, or FAILED");
        }
        if (("FAILED".equals(norm) || "FAIL".equals(norm)) && isBlank(rejectionReason)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Rejection reason is required when marking a child part FAILED.");
        }

        String normalizedResult = "PASS".equals(norm) ? "VERIFIED" : ("FAIL".equals(norm) ? "FAILED" : norm);
        target.setResult(normalizedResult);
        target.setRejectionReason("FAILED".equals(normalizedResult) ? rejectionReason.trim() : null);
        target.setVerifiedBy("PENDING".equals(normalizedResult) ? null : actor);
        target.setVerifiedAt("PENDING".equals(normalizedResult) ? null : Instant.now());

        QaInspection saved = inspectionRepository.save(insp);
        if ("FAILED".equals(normalizedResult)) {
            integrationClient.emitAuditEvent("PART_FAILED", "INSPECTION_IN_PROGRESS", "FAILED",
                    saved.getOrderNumber(), null, saved.getPanelNumber(),
                    "Marked " + target.getQrCodeId() + " FAILED: " + target.getRejectionReason());
        }
        return saved;
    }

    @Transactional
    public QaInspection verifyAllItems(Long inspectionId, boolean verified, String actor) {
        QaInspection insp = getInspectionById(inspectionId);
        if (!"IN_PROGRESS".equals(insp.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INSPECTION_LOCKED",
                    "Completed inspection cannot be edited.");
        }
        Instant now = Instant.now();
        for (QaInspectionItem item : insp.getItems()) {
            item.setResult(verified ? "VERIFIED" : "PENDING");
            item.setRejectionReason(null);
            item.setVerifiedBy(verified ? actor : null);
            item.setVerifiedAt(verified ? now : null);
        }
        return inspectionRepository.save(insp);
    }

    @Transactional
    public QaInspection submitFinalApproval(Long inspectionId, String remarks, String actor) {
        QaInspection insp = getInspectionById(inspectionId);
        if (!"IN_PROGRESS".equals(insp.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INSPECTION_LOCKED",
                    "Inspection is already finalized with status " + insp.getStatus());
        }
        List<String> failed = insp.getItems().stream()
                .filter(i -> "FAILED".equalsIgnoreCase(i.getResult()) || "FAIL".equalsIgnoreCase(i.getResult()))
                .map(i -> (i.getQrCodeId() != null ? i.getQrCodeId() : i.getCheckCode()))
                .toList();
        if (!failed.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "INSPECTION_HAS_FAILURES",
                    "Cannot approve product with failed child part(s): " + String.join(", ", failed));
        }
        List<String> pending = insp.getItems().stream()
                .filter(i -> !"VERIFIED".equalsIgnoreCase(i.getResult()) && !"PASS".equalsIgnoreCase(i.getResult()))
                .map(i -> (i.getQrCodeId() != null ? i.getQrCodeId() : i.getCheckCode()))
                .toList();
        if (!pending.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "INSPECTION_INCOMPLETE",
                    "All child parts must be checked & verified before Final Approval (" + pending.size() + " remaining).");
        }

        insp.setResult("PASS");
        insp.setStatus("PASS");
        insp.setDisposition("RELEASE");
        insp.setInspectorId(actor);
        insp.setRemarks(!isBlank(remarks) ? remarks.trim() : "All " + insp.getItems().size() + " child parts verified OK");

        List<NonConformance> openNcrs = nonConformanceRepository
                .findByProductionOrderIdOrderByCreatedAtDesc(insp.getProductionOrderId());
        for (NonConformance ncr : openNcrs) {
            if (!"CLOSED".equals(ncr.getStatus())) {
                ncr.setStatus("CLOSED");
                ncr.setClosedBy(actor);
                ncr.setClosedAt(Instant.now());
                ncr.setActionRemarks("Closed upon Quality approval " + insp.getInspectionNumber());
                nonConformanceRepository.save(ncr);
            }
        }

        QaInspection saved = inspectionRepository.save(insp);
        integrationClient.updateOrderQaStatus(saved.getProductionOrderId(), "APPROVED",
                "QA " + saved.getInspectionNumber() + " APPROVED");
        integrationClient.emitAuditEvent("PRODUCT_APPROVED", "INSPECTION_IN_PROGRESS", "APPROVED",
                saved.getOrderNumber(), null, saved.getPanelNumber(),
                "Final Approval granted by " + actor + " (" + saved.getInspectionNumber() + ")");
        return saved;
    }

    @Transactional
    public Map<String, Object> submitRejection(
            Long inspectionId, String defectCode, String reason, String severity, String disposition, String actor) {
        QaInspection insp = getInspectionById(inspectionId);
        if (!"IN_PROGRESS".equals(insp.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INSPECTION_LOCKED",
                    "Inspection is already finalized with status " + insp.getStatus());
        }
        String resolvedReason = !isBlank(reason) ? reason.trim() : insp.getItems().stream()
                .filter(i -> !isBlank(i.getRejectionReason()))
                .map(i -> (i.getQrCodeId() != null ? i.getQrCodeId() : i.getCheckCode()) + ": " + i.getRejectionReason())
                .reduce((a, b) -> a + "; " + b)
                .orElse("");
        if (isBlank(resolvedReason)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Rejection reason or at least one failed child part reason is required.");
        }
        String resolvedDisp = !isBlank(disposition) ? disposition.trim().toUpperCase() : "REWORK";
        if (!FAIL_DISPOSITIONS.contains(resolvedDisp)) {
            resolvedDisp = "REWORK";
        }

        insp.setResult("FAIL");
        insp.setDisposition(resolvedDisp);
        insp.setStatus("HOLD".equals(resolvedDisp) ? "HOLD" : ("REWORK".equals(resolvedDisp) ? "REWORK_REQUIRED" : "FAIL"));
        insp.setInspectorId(actor);
        insp.setRemarks(resolvedReason);
        QaInspection savedInsp = inspectionRepository.save(insp);

        NonConformance ncr = new NonConformance();
        ncr.setNcrNumber("NCR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        ncr.setInspectionId(savedInsp.getId());
        ncr.setInspectionNumber(savedInsp.getInspectionNumber());
        ncr.setProductionOrderId(savedInsp.getProductionOrderId());
        ncr.setOrderNumber(savedInsp.getOrderNumber());
        ncr.setDefectCode(!isBlank(defectCode) ? defectCode.trim().toUpperCase() : "QUALITY_CHECK_FAIL");
        ncr.setDescription(resolvedReason);
        ncr.setSeverity(!isBlank(severity) ? severity.trim().toUpperCase() : "MAJOR");
        ncr.setDisposition(resolvedDisp);
        ncr.setStatus("REWORK".equals(resolvedDisp) ? "IN_REWORK" : "OPEN");
        ncr.setCreatedBy(actor);
        NonConformance savedNcr = nonConformanceRepository.save(ncr);

        String targetOrderStatus = "HOLD".equals(resolvedDisp) ? "HOLD" : "REJECTED";
        integrationClient.updateOrderQaStatus(savedInsp.getProductionOrderId(), targetOrderStatus,
                "QA " + savedInsp.getInspectionNumber() + " REJECTED: " + resolvedReason);
        integrationClient.emitAuditEvent("PRODUCT_REJECTED", "INSPECTION_IN_PROGRESS", targetOrderStatus,
                savedInsp.getOrderNumber(), null, savedInsp.getPanelNumber(),
                "Rejected in Quality (" + savedNcr.getNcrNumber() + "): " + resolvedReason);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("inspection", savedInsp);
        response.put("nonConformance", savedNcr);
        return response;
    }

    @Transactional
    public Map<String, Object> recordInspection(InspectionRequest req, String actor) {
        return createInspectionInternal(req, null, actor);
    }

    @Transactional
    public Map<String, Object> reinspect(Long previousInspectionId, InspectionRequest req, String actor) {
        QaInspection previous = getInspectionById(previousInspectionId);
        if (req.getProductionOrderId() == null) {
            req.setProductionOrderId(previous.getProductionOrderId());
        } else if (!previous.getProductionOrderId().equals(req.getProductionOrderId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Reinspection order ID does not match original inspection");
        }
        return createInspectionInternal(req, previous.getId(), actor);
    }

    private Map<String, Object> createInspectionInternal(
            InspectionRequest req, Long parentInspectionId, String actor) {
        ProductionOrderInfo order = integrationClient.getOrder(req.getProductionOrderId());
        if (!INSPECTABLE_ORDER_STATUSES.contains(order.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_OPEN",
                    "Order " + order.orderNumber() + " is not ready for QA inspection (status: " + order.status() + ")");
        }

        String result = req.getResult().trim().toUpperCase();
        if (!"PASS".equals(result) && !"FAIL".equals(result)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Inspection result must be PASS or FAIL");
        }

        if ("PASS".equals(result) && req.getItems() != null) {
            boolean anyFailedItem = req.getItems().stream()
                    .anyMatch(i -> "FAIL".equalsIgnoreCase(i.getResult()) || "FAILED".equalsIgnoreCase(i.getResult()));
            if (anyFailedItem) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "Inspection result cannot be PASS when checklist contains FAIL items");
            }
        }

        String disposition;
        NonConformanceInput ncrInput = req.getNonConformance();
        if ("FAIL".equals(result)) {
            if (ncrInput == null || isBlank(ncrInput.getDefectCode()) || isBlank(ncrInput.getDescription())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "QA FAIL requires nonConformance defectCode and description");
            }
            disposition = !isBlank(ncrInput.getDisposition()) ? ncrInput.getDisposition().trim().toUpperCase()
                    : (!isBlank(req.getDisposition()) ? req.getDisposition().trim().toUpperCase() : "REWORK");
            if (!FAIL_DISPOSITIONS.contains(disposition)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "FAIL disposition must be REWORK, SCRAP, or HOLD");
            }
        } else {
            disposition = "RELEASE";
        }

        List<QaInspection> priorList = inspectionRepository
                .findByProductionOrderIdOrderByAttemptNumberAsc(order.id());
        int attempt = priorList.size() + 1;

        QaInspection inspection = new QaInspection();
        inspection.setInspectionNumber("QA-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        inspection.setProductionOrderId(order.id());
        inspection.setOrderNumber(order.orderNumber());
        inspection.setProductNumber(order.productNumber());
        inspection.setPanelNumber(order.panelNumber());
        inspection.setPlantNumber(order.plantNumber());
        inspection.setBomNumber(order.bomNumber());
        inspection.setAttemptNumber(attempt);
        inspection.setResult(result);
        inspection.setDisposition(disposition);
        inspection.setStatus("PASS".equals(result) ? "PASS"
                : ("REWORK".equals(disposition) ? "REWORK_REQUIRED"
                        : ("HOLD".equals(disposition) ? "HOLD" : "FAIL")));
        inspection.setInspectorId(actor);
        inspection.setRemarks(req.getRemarks());
        inspection.setParentInspectionId(parentInspectionId);

        if (req.getItems() != null) {
            for (ChecklistItemDto itemDto : req.getItems()) {
                QaInspectionItem item = new QaInspectionItem();
                item.setCheckCode(itemDto.getCheckCode().trim());
                item.setCheckName(itemDto.getCheckName().trim());
                item.setSpecification(itemDto.getSpecification());
                item.setMeasuredValue(itemDto.getMeasuredValue());
                item.setQrCodeId(itemDto.getMeasuredValue());
                item.setUnit(itemDto.getUnit());
                item.setResult(itemDto.getResult().trim().toUpperCase());
                item.setRemarks(itemDto.getRemarks());
                inspection.addItem(item);
            }
        }

        QaInspection savedInspection = inspectionRepository.save(inspection);
        NonConformance savedNcr = null;

        if ("FAIL".equals(result)) {
            NonConformance ncr = new NonConformance();
            ncr.setNcrNumber("NCR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
            ncr.setInspectionId(savedInspection.getId());
            ncr.setInspectionNumber(savedInspection.getInspectionNumber());
            ncr.setProductionOrderId(order.id());
            ncr.setOrderNumber(order.orderNumber());
            ncr.setDefectCode(ncrInput.getDefectCode().trim().toUpperCase());
            ncr.setDescription(ncrInput.getDescription().trim());
            ncr.setSeverity(isBlank(ncrInput.getSeverity()) ? "MAJOR" : ncrInput.getSeverity().trim().toUpperCase());
            ncr.setDisposition(disposition);
            ncr.setStatus("REWORK".equals(disposition) ? "IN_REWORK" : "OPEN");
            ncr.setCreatedBy(actor);
            savedNcr = nonConformanceRepository.save(ncr);

            String targetOrderStatus = "HOLD".equals(disposition) ? "HOLD" : "QA_FAIL";
            integrationClient.updateOrderQaStatus(order.id(), targetOrderStatus,
                    "QA " + savedInspection.getInspectionNumber() + " FAIL (" + disposition + ")");
        } else {
            List<NonConformance> openNcrs = nonConformanceRepository
                    .findByProductionOrderIdOrderByCreatedAtDesc(order.id());
            for (NonConformance ncr : openNcrs) {
                if (!"CLOSED".equals(ncr.getStatus())) {
                    ncr.setStatus("CLOSED");
                    ncr.setClosedBy(actor);
                    ncr.setClosedAt(Instant.now());
                    ncr.setActionRemarks("Closed upon QA PASS " + savedInspection.getInspectionNumber());
                    nonConformanceRepository.save(ncr);
                }
            }
            integrationClient.updateOrderQaStatus(order.id(), "QA_PASS",
                    "QA " + savedInspection.getInspectionNumber() + " PASS");
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("inspection", savedInspection);
        if (savedNcr != null) {
            response.put("nonConformance", savedNcr);
        }
        return response;
    }

    @Transactional
    public NonConformance updateDisposition(Long ncrId, DispositionRequest req, String actor) {
        NonConformance ncr = nonConformanceRepository.findById(ncrId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "NonConformance not found: " + ncrId));

        String disposition = req.getDisposition().trim().toUpperCase();
        ncr.setDisposition(disposition);
        ncr.setActionRemarks(req.getActionRemarks());

        if (!isBlank(req.getStatus())) {
            ncr.setStatus(req.getStatus().trim().toUpperCase());
        } else if ("REWORK".equals(disposition)) {
            ncr.setStatus("IN_REWORK");
            integrationClient.updateOrderQaStatus(ncr.getProductionOrderId(), "REWORK",
                    "NCR " + ncr.getNcrNumber() + " dispositioned to REWORK");
        } else if ("HOLD".equals(disposition)) {
            ncr.setStatus("OPEN");
            integrationClient.updateOrderQaStatus(ncr.getProductionOrderId(), "HOLD",
                    "NCR " + ncr.getNcrNumber() + " placed on HOLD");
        } else if ("USE_AS_IS".equals(disposition) || "SCRAP".equals(disposition)) {
            ncr.setStatus("CLOSED");
            ncr.setClosedBy(actor);
            ncr.setClosedAt(Instant.now());
            if ("SCRAP".equals(disposition)) {
                integrationClient.updateOrderQaStatus(ncr.getProductionOrderId(), "QA_FAIL",
                        "NCR " + ncr.getNcrNumber() + " dispositioned as SCRAP");
            }
        }

        return nonConformanceRepository.save(ncr);
    }

    @Transactional(readOnly = true)
    public List<QaInspection> getAllInspections() {
        return inspectionRepository.findAllByOrderByInspectedAtDesc();
    }

    @Transactional(readOnly = true)
    public QaInspection getInspectionById(Long id) {
        return inspectionRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "QA Inspection not found: " + id));
    }

    @Transactional(readOnly = true)
    public List<QaInspection> getOrderInspections(Long orderId) {
        return inspectionRepository.findByProductionOrderIdOrderByAttemptNumberAsc(orderId);
    }

    @Transactional(readOnly = true)
    public List<NonConformance> getAllNonConformances() {
        return nonConformanceRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getQaSummary() {
        List<QaInspection> inspections = inspectionRepository.findAllByOrderByInspectedAtDesc();
        List<NonConformance> ncrs = nonConformanceRepository.findAllByOrderByCreatedAtDesc();

        long inProgressCount = inspections.stream().filter(i -> "IN_PROGRESS".equals(i.getStatus())).count();
        long passCount = inspections.stream().filter(i -> "PASS".equals(i.getResult())).count();
        long failCount = inspections.stream().filter(i -> "FAIL".equals(i.getResult())).count();
        long reinspectionCount = inspections.stream().filter(i -> i.getAttemptNumber() > 1).count();
        long openNcrs = ncrs.stream().filter(n -> !"CLOSED".equals(n.getStatus())).count();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalInspections", inspections.size());
        summary.put("inspectionsInProgress", inProgressCount);
        summary.put("passedCount", passCount);
        summary.put("failedCount", failCount);
        summary.put("reinspectionCount", reinspectionCount);
        summary.put("openNcrs", openNcrs);
        summary.put("totalNcrs", ncrs.size());
        summary.put("firstPassYieldPercent", (passCount + failCount) > 0
                ? (double) Math.round((passCount * 10000.0) / (passCount + failCount)) / 100.0 : 0.0);
        return summary;
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
