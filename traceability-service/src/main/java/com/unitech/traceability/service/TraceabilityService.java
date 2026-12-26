package com.unitech.traceability.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.unitech.traceability.client.TraceabilityIntegrationClient;
import com.unitech.traceability.client.TraceabilityIntegrationClient.ComponentAssignmentInfo;
import com.unitech.traceability.client.TraceabilityIntegrationClient.OrderLineInfo;
import com.unitech.traceability.client.TraceabilityIntegrationClient.ProductionEventInfo;
import com.unitech.traceability.client.TraceabilityIntegrationClient.ProductionOrderInfo;
import com.unitech.traceability.client.TraceabilityIntegrationClient.QaInspectionInfo;
import com.unitech.traceability.dto.CreateFinishedProductRequest;
import com.unitech.traceability.dto.DeliveryRequest;
import com.unitech.traceability.dto.ReplacementRequest;
import com.unitech.traceability.entity.ComponentReplacement;
import com.unitech.traceability.entity.EnterpriseAuditEvent;
import com.unitech.traceability.entity.FinishedProduct;
import com.unitech.traceability.entity.GenealogyLink;
import com.unitech.traceability.entity.TraceabilityEvent;
import com.unitech.traceability.entity.TraceabilityLookupLog;
import com.unitech.traceability.exception.ApiException;
import com.unitech.traceability.repository.ComponentReplacementRepository;
import com.unitech.traceability.repository.EnterpriseAuditEventRepository;
import com.unitech.traceability.repository.FinishedProductRepository;
import com.unitech.traceability.repository.GenealogyLinkRepository;
import com.unitech.traceability.repository.TraceabilityLookupLogRepository;
import com.unitech.traceability.util.FinalQrPayloadBuilder;
import com.unitech.traceability.util.QRCodeUtil;
import com.unitech.traceability.util.TraceabilityExcelGenerator;
import com.unitech.traceability.util.TraceabilityPdfGenerator;

@Service
public class TraceabilityService {

    private static final Pattern MAIN_QR_PATTERN = Pattern.compile("(UT-FP-[A-Z0-9]{8,24})", Pattern.CASE_INSENSITIVE);
    private static final Set<String> APPROVED_ORDER_STATUSES = Set.of(
            "APPROVED", "QA_PASS", "RELEASED_TO_FINAL");

    private final FinishedProductRepository productRepository;
    private final TraceabilityLookupLogRepository lookupLogRepository;
    private final TraceabilityIntegrationClient integrationClient;
    private final QRCodeUtil qrCodeUtil;
    private final FinalQrPayloadBuilder qrPayloadBuilder;
    private final TraceabilityPdfGenerator pdfGenerator;
    private final TraceabilityExcelGenerator excelGenerator;
    private final GenealogyLinkRepository genealogyLinkRepository;
    private final ComponentReplacementRepository replacementRepository;
    private final EnterpriseAuditEventRepository auditEventRepository;

    public TraceabilityService(
            FinishedProductRepository productRepository,
            TraceabilityLookupLogRepository lookupLogRepository,
            TraceabilityIntegrationClient integrationClient,
            QRCodeUtil qrCodeUtil,
            TraceabilityPdfGenerator pdfGenerator,
            TraceabilityExcelGenerator excelGenerator) {
        this(productRepository, lookupLogRepository, integrationClient, qrUtilOrDefault(qrCodeUtil), pdfGenerator,
                excelGenOrDefault(excelGenerator), null, null, null, new FinalQrPayloadBuilder("Asia/Kolkata"));
    }

    private static QRCodeUtil qrUtilOrDefault(QRCodeUtil u) {
        return u;
    }

    private static TraceabilityExcelGenerator excelGenOrDefault(TraceabilityExcelGenerator g) {
        return g;
    }

    public TraceabilityService(
            FinishedProductRepository productRepository,
            TraceabilityLookupLogRepository lookupLogRepository,
            TraceabilityIntegrationClient integrationClient,
            QRCodeUtil qrCodeUtil,
            TraceabilityPdfGenerator pdfGenerator,
            TraceabilityExcelGenerator excelGenerator,
            GenealogyLinkRepository genealogyLinkRepository,
            ComponentReplacementRepository replacementRepository,
            EnterpriseAuditEventRepository auditEventRepository) {
        this(productRepository, lookupLogRepository, integrationClient, qrCodeUtil, pdfGenerator, excelGenerator,
                genealogyLinkRepository, replacementRepository, auditEventRepository,
                new FinalQrPayloadBuilder("Asia/Kolkata"));
    }

    @Autowired
    public TraceabilityService(
            FinishedProductRepository productRepository,
            TraceabilityLookupLogRepository lookupLogRepository,
            TraceabilityIntegrationClient integrationClient,
            QRCodeUtil qrCodeUtil,
            TraceabilityPdfGenerator pdfGenerator,
            TraceabilityExcelGenerator excelGenerator,
            GenealogyLinkRepository genealogyLinkRepository,
            ComponentReplacementRepository replacementRepository,
            EnterpriseAuditEventRepository auditEventRepository,
            FinalQrPayloadBuilder qrPayloadBuilder) {
        this.productRepository = productRepository;
        this.lookupLogRepository = lookupLogRepository;
        this.integrationClient = integrationClient;
        this.qrCodeUtil = qrCodeUtil;
        this.pdfGenerator = pdfGenerator;
        this.excelGenerator = excelGenerator;
        this.genealogyLinkRepository = genealogyLinkRepository;
        this.replacementRepository = replacementRepository;
        this.auditEventRepository = auditEventRepository;
        this.qrPayloadBuilder = qrPayloadBuilder != null
                ? qrPayloadBuilder
                : new FinalQrPayloadBuilder("Asia/Kolkata");
    }

    @Transactional
    public Map<String, Object> createFinishedProduct(CreateFinishedProductRequest req, String actor) {
        if (req.getIdempotencyKey() != null && !req.getIdempotencyKey().isBlank()) {
            var existing = productRepository.findByIdempotencyKey(req.getIdempotencyKey().trim());
            if (existing.isPresent()) {
                return toResponse(existing.get(), fetchQaHistorySafely(existing.get().getProductionOrderId()));
            }
        }

        var existingByOrder = productRepository.findByProductionOrderId(req.getProductionOrderId());
        if (existingByOrder.isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                    "Final product identity already exists for production order " + req.getProductionOrderId());
        }

        ProductionOrderInfo order = integrationClient.getOrder(req.getProductionOrderId());
        List<QaInspectionInfo> qaHistory = integrationClient.getOrderInspections(order.id());
        QaInspectionInfo latestQa = qaHistory.isEmpty() ? null : qaHistory.get(qaHistory.size() - 1);

        if (latestQa == null || !"PASS".equalsIgnoreCase(latestQa.result())
                || (order.status() == null || !APPROVED_ORDER_STATUSES.contains(order.status().toUpperCase()))) {
            throw new ApiException(HttpStatus.CONFLICT, "QA_NOT_PASSED",
                    "Final product release and Final QR generation blocked until Quality Approval (order status: "
                            + order.status() + ")");
        }

        List<ComponentAssignmentInfo> assignments = integrationClient.getOrderComponents(order.id());
        List<ProductionEventInfo> prodEvents = integrationClient.getOrderEvents(order.id());
        List<Map<String, Object>> storeIssues = integrationClient.getOrderStoreIssues(order.id());

        String rawPrefix = (order.productNumber() != null && !order.productNumber().isBlank())
                ? order.productNumber().trim()
                : order.panelNumber().trim();
        String safePrefix = rawPrefix.toUpperCase().replaceAll("[^A-Z0-9_-]", "-");
        if (safePrefix.length() > 24) safePrefix = safePrefix.substring(0, 24);
        String yearStr = String.valueOf(LocalDate.now(ZoneOffset.UTC).getYear());
        String productUid = generateUniqueSerialNumber(safePrefix, yearStr);
        String mainQrId = generateUniqueMainQrId();

        FinishedProduct fp = new FinishedProduct();
        fp.setProductUid(productUid);
        fp.setProductNumber(order.productNumber());
        fp.setPanelNumber(order.panelNumber());
        fp.setPlantNumber(order.plantNumber() != null ? order.plantNumber() : "1000");
        fp.setProductionOrderId(order.id());
        fp.setProductionOrderNumber(order.orderNumber());
        fp.setBomId(order.bomId());
        fp.setBomNumber(order.bomNumber());
        fp.setBomRevision(order.bomRevision());
        fp.setMainQrId(mainQrId);
        fp.setProductionStartedAt(order.startedAt());
        fp.setProductionCompletedAt(order.completedAt());
        Set<String> operatorsSet = new LinkedHashSet<>();
        for (ComponentAssignmentInfo a : assignments) {
            if ("ASSIGNED".equalsIgnoreCase(a.status()) && a.scannedBy() != null && !a.scannedBy().isBlank()) {
                operatorsSet.add(a.scannedBy().trim());
            }
        }
        if (order.completedBy() != null && !order.completedBy().isBlank()) {
            operatorsSet.add(order.completedBy().trim());
        } else if (operatorsSet.isEmpty() && order.assignedOperator() != null && !order.assignedOperator().isBlank()) {
            operatorsSet.add(order.assignedOperator().trim());
        }
        String joinedOperators = operatorsSet.isEmpty() ? null : String.join(", ", operatorsSet);
        if (joinedOperators != null && joinedOperators.length() > 495) {
            joinedOperators = joinedOperators.substring(0, 495);
        }
        fp.setProductionOperator(joinedOperators);
        fp.setStoreRequestNumber(order.storeRequestNumber() != null ? order.storeRequestNumber() : order.orderNumber());
        fp.setStoreIssuedBy(order.storeCompletedBy());
        fp.setStoreIssuedAt(order.storeCompletedAt());
        fp.setQaStatus(latestQa.result());
        fp.setLatestInspectionNumber(latestQa.inspectionNumber());
        fp.setQaInspector(latestQa.inspectorId());
        fp.setQaInspectedAt(latestQa.inspectedAt());
        fp.setReleaseStatus("RELEASED");
        fp.setDeliveryStatus("NOT_DELIVERED");
        fp.setReleasedBy(actor);
        fp.setIdempotencyKey(req.getIdempotencyKey() != null && !req.getIdempotencyKey().isBlank()
                ? req.getIdempotencyKey().trim() : null);

        Map<String, ComponentAssignmentInfo> assignmentByQr = new LinkedHashMap<>();
        for (ComponentAssignmentInfo a : assignments) {
            if ("ASSIGNED".equalsIgnoreCase(a.status())) {
                assignmentByQr.put(a.qrCodeId(), a);
            }
        }

        if (order.lines() != null) {
            for (OrderLineInfo line : order.lines()) {
                ComponentAssignmentInfo asgn = assignmentByQr.get(line.qrCodeId());
                GenealogyLink link = new GenealogyLink();
                link.setBomItemRef(line.bomItemId());
                link.setItemNumber(line.itemNumber());
                link.setComponentNumber(line.componentNumber());
                link.setComponentDescription(line.description());
                link.setQrCodeId(line.qrCodeId());
                link.setRequiredQty(line.requiredQty());
                link.setAssignedQty(asgn != null ? asgn.assignedQty() : line.assignedQty());
                link.setUnit(line.unit());
                link.setStoreIssueRef(asgn != null && asgn.storeIssueRef() != null
                        ? asgn.storeIssueRef() : fp.getStoreRequestNumber());
                link.setStationName(asgn != null && asgn.stationName() != null ? asgn.stationName() : line.stationName());
                link.setConsumptionMethod(asgn != null && asgn.consumptionMethod() != null
                        ? asgn.consumptionMethod() : "QR_SCAN");
                link.setLifecycleStatus("ACTIVE");
                link.setScannedBy(asgn != null ? asgn.scannedBy() : null);
                link.setScannedAt(asgn != null ? asgn.scannedAt() : null);
                link.setProductionAssignmentRef(asgn != null ? asgn.id() : null);
                fp.addGenealogyLink(link);
            }
        }

        if (fp.getStoreIssuedAt() != null) {
            TraceabilityEvent storeEv = new TraceabilityEvent();
            storeEv.setEventType("MATERIAL_ISSUED");
            storeEv.setSourceService("STORE-SERVICE");
            storeEv.setSourceReference(fp.getStoreRequestNumber());
            storeEv.setActorId(fp.getStoreIssuedBy() != null ? fp.getStoreIssuedBy() : "STORE");
            storeEv.setEventTime(fp.getStoreIssuedAt());
            storeEv.setPayloadSnapshot("All child parts issued under Request " + fp.getStoreRequestNumber());
            fp.addEvent(storeEv);
        }

        for (Map<String, Object> issue : storeIssues) {
            TraceabilityEvent ev = new TraceabilityEvent();
            ev.setEventType("MATERIAL_ISSUED");
            ev.setSourceService("STORE-SERVICE");
            ev.setSourceReference(String.valueOf(issue.getOrDefault("issueNumber", "")));
            ev.setActorId(String.valueOf(issue.getOrDefault("issuedBy", "STORE")));
            ev.setEventTime(parseInstant(issue.get("issuedAt")));
            ev.setPayloadSnapshot("Component " + issue.get("componentNumber") + " qty=" + issue.get("issuedQty")
                    + " " + issue.get("unit") + " (" + issue.get("status") + ")");
            fp.addEvent(ev);
        }

        for (ProductionEventInfo pe : prodEvents) {
            TraceabilityEvent ev = new TraceabilityEvent();
            ev.setEventType(pe.eventType());
            ev.setSourceService("PRODUCTION-SERVICE");
            ev.setSourceReference(order.orderNumber());
            ev.setActorId(pe.actorId());
            ev.setEventTime(pe.eventTime() != null ? pe.eventTime() : Instant.now());
            ev.setPayloadSnapshot(pe.remarks());
            fp.addEvent(ev);
        }

        for (QaInspectionInfo qi : qaHistory) {
            TraceabilityEvent ev = new TraceabilityEvent();
            ev.setEventType("QA_INSPECTION_" + qi.result());
            ev.setSourceService("QA-SERVICE");
            ev.setSourceReference(qi.inspectionNumber());
            ev.setActorId(qi.inspectorId());
            ev.setEventTime(qi.inspectedAt() != null ? qi.inspectedAt() : Instant.now());
            ev.setPayloadSnapshot("Attempt #" + qi.attemptNumber() + " -> " + qi.result()
                    + " (" + qi.disposition() + ") " + (qi.remarks() != null ? qi.remarks() : ""));
            fp.addEvent(ev);
        }

        TraceabilityEvent releaseEvent = new TraceabilityEvent();
        releaseEvent.setEventType("FINAL_PRODUCT_RELEASED");
        releaseEvent.setSourceService("TRACEABILITY-SERVICE");
        releaseEvent.setSourceReference(productUid);
        releaseEvent.setActorId(actor);
        releaseEvent.setEventTime(Instant.now());
        releaseEvent.setPayloadSnapshot("Serial " + productUid + " | Final QR " + mainQrId + " created");
        fp.addEvent(releaseEvent);

        FinishedProduct saved = productRepository.save(fp);
        integrationClient.markOrderReleasedToFinal(order.id(), saved.getProductUid());
        saveAuditLocal(actor, "QUALITY", "QUALITY", "FINAL_QR_GENERATED", "APPROVED", "APPROVED",
                saved.getProductionOrderNumber(), saved.getProductUid(), saved.getPanelNumber(),
                "Generated Final Product Serial " + saved.getProductUid() + " & Final QR " + saved.getMainQrId());

        return toResponse(saved, qaHistory);
    }

    @Transactional
    public Map<String, Object> recordDelivery(String productUid, DeliveryRequest req, String actor) {
        FinishedProduct fp = findProductByUid(productUid);
        if (!"PASS".equalsIgnoreCase(fp.getQaStatus()) && !"APPROVED".equalsIgnoreCase(fp.getQaStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "QA_NOT_PASSED",
                    "Only Quality Approved products can be delivered.");
        }
        String prevStatus = "DELIVERED".equalsIgnoreCase(fp.getDeliveryStatus()) ? "DELIVERED" : "APPROVED";
        Instant delDate = parseDeliveryDate(req.getDeliveryDate());

        fp.setDeliveryStatus("DELIVERED");
        fp.setDeliveryDate(delDate);
        fp.setCustomerName(req.getCustomerName().trim());
        fp.setDeliveryReferenceNumber(req.getDeliveryReferenceNumber().trim());
        fp.setDeliveredBy(actor);
        fp.setDeliveryRecordedAt(Instant.now());

        TraceabilityEvent delEvent = new TraceabilityEvent();
        delEvent.setEventType("PRODUCT_DELIVERED");
        delEvent.setSourceService("TRACEABILITY-SERVICE");
        delEvent.setSourceReference(req.getDeliveryReferenceNumber().trim());
        delEvent.setActorId(actor);
        delEvent.setEventTime(Instant.now());
        delEvent.setPayloadSnapshot("Delivered to " + fp.getCustomerName()
                + " | Ref: " + fp.getDeliveryReferenceNumber());
        fp.addEvent(delEvent);

        FinishedProduct saved = productRepository.save(fp);
        saveAuditLocal(actor, "USER", "QUALITY", "PRODUCT_DELIVERED", prevStatus, "DELIVERED",
                saved.getProductionOrderNumber(), saved.getProductUid(), saved.getPanelNumber(),
                "Delivered to customer '" + saved.getCustomerName() + "' (Ref: " + saved.getDeliveryReferenceNumber() + ")");

        return toResponse(saved, fetchQaHistorySafely(saved.getProductionOrderId()));
    }

    @Transactional
    public Map<String, Object> recordReplacement(String productUid, ReplacementRequest req, String actor) {
        FinishedProduct fp = findProductByUid(productUid);
        String originalId = req.getOriginalChildPartId().trim();
        String replacementId = req.getReplacementChildPartId().trim();

        if (originalId.equalsIgnoreCase(replacementId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Replacement Child Part ID cannot be the same as Original Child Part ID.");
        }

        GenealogyLink targetLink = fp.getGenealogyLinks().stream()
                .filter(g -> (req.getGenealogyLinkId() != null && g.getId().equals(req.getGenealogyLinkId()))
                        || g.getQrCodeId().equalsIgnoreCase(originalId))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Original Child Part ID '" + originalId + "' not found in Product " + productUid));

        if ((genealogyLinkRepository != null && genealogyLinkRepository.existsByQrCodeId(replacementId))
                || (replacementRepository != null && replacementRepository.existsByReplacementChildPartId(replacementId))) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_CHILD_PART_ID",
                    "Replacement Child Part ID '" + replacementId + "' is already recorded in an existing product.");
        }

        Instant replDate = parseDeliveryDate(req.getReplacementDate());
        String replCompId = (req.getReplacementComponentId() != null && !req.getReplacementComponentId().isBlank())
                ? req.getReplacementComponentId().trim()
                : targetLink.getComponentNumber();
        String replacedBy = (req.getReplacedBy() != null && !req.getReplacedBy().isBlank())
                ? req.getReplacedBy().trim()
                : actor;

        ComponentReplacement replacement = new ComponentReplacement();
        replacement.setGenealogyLinkId(targetLink.getId());
        replacement.setOriginalChildPartId(targetLink.getQrCodeId());
        replacement.setOriginalComponentId(targetLink.getComponentNumber());
        replacement.setOriginalComponentDescription(targetLink.getComponentDescription());
        replacement.setReplacementChildPartId(replacementId);
        replacement.setReplacementComponentId(replCompId);
        replacement.setReplacementDate(replDate);
        replacement.setReplacementReason(req.getReplacementReason().trim());
        replacement.setReplacedBy(replacedBy);
        replacement.setServiceReference(req.getServiceReference().trim());
        replacement.setRecordedBy(actor);

        // Preserve original genealogy record permanently; only flag lifecycleStatus = REPLACED
        targetLink.setLifecycleStatus("REPLACED");
        fp.addReplacement(replacement);
        fp.setHasReplacement(true);
        fp.setLatestReplacementAt(Instant.now());

        TraceabilityEvent replEvent = new TraceabilityEvent();
        replEvent.setEventType("REPLACEMENT_RECORDED");
        replEvent.setSourceService("TRACEABILITY-SERVICE");
        replEvent.setSourceReference(req.getServiceReference().trim());
        replEvent.setActorId(actor);
        replEvent.setEventTime(Instant.now());
        replEvent.setPayloadSnapshot("Replaced " + targetLink.getQrCodeId() + " -> " + replacementId
                + " | Reason: " + req.getReplacementReason().trim());
        fp.addEvent(replEvent);

        FinishedProduct saved = productRepository.save(fp);
        String prevSt = fp.getDeliveryStatus() != null && "DELIVERED".equals(fp.getDeliveryStatus())
                ? "DELIVERED" : "APPROVED";
        saveAuditLocal(actor, "USER", "QUALITY", "REPLACEMENT_RECORDED", prevSt, "REPLACEMENT_RECORDED",
                saved.getProductionOrderNumber(), saved.getProductUid(), saved.getPanelNumber(),
                "Replaced " + targetLink.getQrCodeId() + " with " + replacementId + " (" + req.getServiceReference().trim() + ")");

        return toResponse(saved, fetchQaHistorySafely(saved.getProductionOrderId()));
    }

    @Transactional
    public EnterpriseAuditEvent recordAuditLog(Map<String, Object> body, String fallbackActor) {
        if (auditEventRepository == null) {
            return new EnterpriseAuditEvent();
        }
        EnterpriseAuditEvent ev = new EnterpriseAuditEvent();
        ev.setUserId(strOr(body.get("userId"), fallbackActor != null ? fallbackActor : "SYSTEM"));
        ev.setUserRole(strOr(body.get("userRole"), "USER"));
        ev.setDepartment(strOr(body.get("department"), "ALL"));
        ev.setAction(strOr(body.get("action"), "EVENT"));
        ev.setPreviousStatus(strOrNull(body.get("previousStatus")));
        ev.setNewStatus(strOrNull(body.get("newStatus")));
        ev.setRequestNumber(strOrNull(body.get("requestNumber")));
        ev.setProductSerialNumber(strOrNull(body.get("productSerialNumber")));
        ev.setPanelNumber(strOrNull(body.get("panelNumber")));
        ev.setDetails(strOrNull(body.get("details")));
        return auditEventRepository.save(ev);
    }

    @Transactional(readOnly = true)
    public List<EnterpriseAuditEvent> queryAuditLogs(
            String requestNumber, String serialNumber, String department, String action) {
        if (auditEventRepository == null) return List.of();
        return auditEventRepository.findAllByOrderByOccurredAtDesc().stream()
                .filter(e -> requestNumber == null || requestNumber.isBlank()
                        || (e.getRequestNumber() != null && e.getRequestNumber().toLowerCase().contains(requestNumber.trim().toLowerCase())))
                .filter(e -> serialNumber == null || serialNumber.isBlank()
                        || (e.getProductSerialNumber() != null && e.getProductSerialNumber().toLowerCase().contains(serialNumber.trim().toLowerCase())))
                .filter(e -> department == null || department.isBlank() || "ALL".equalsIgnoreCase(department)
                        || department.equalsIgnoreCase(e.getDepartment()))
                .filter(e -> action == null || action.isBlank()
                        || (e.getAction() != null && e.getAction().toLowerCase().contains(action.trim().toLowerCase())))
                .limit(500)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getAllFinishedProducts() {
        return productRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toSummaryResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getByProductUid(String productUid) {
        FinishedProduct fp = findProductByUid(productUid);
        return toResponse(fp, fetchQaHistorySafely(fp.getProductionOrderId()));
    }

    @Transactional
    public Map<String, Object> lookupByMainQrId(String mainQrId, String actor) {
        String query = extractQrIdOrRaw(mainQrId);
        FinishedProduct fp = productRepository.findByMainQrId(query)
                .or(() -> productRepository.findByProductUid(query))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QR_NOT_FOUND",
                        "Final Product QR ID not recognised: " + mainQrId));

        TraceabilityLookupLog log = new TraceabilityLookupLog();
        log.setMainQrId(fp.getMainQrId());
        log.setProductUid(fp.getProductUid());
        log.setLookedUpBy(actor != null ? actor : "SYSTEM");
        lookupLogRepository.save(log);

        return toResponse(fp, fetchQaHistorySafely(fp.getProductionOrderId()));
    }

    @Transactional
    public Map<String, Object> lookupSmart(String rawQuery, String actor) {
        if (rawQuery == null || rawQuery.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Enter or scan QR Code, Product Number, or Panel Number");
        }
        String trimmed = rawQuery.trim();
        String candidateQr = extractQrIdOrRaw(trimmed);

        Optional<FinishedProduct> found = productRepository.findByMainQrId(candidateQr);
        if (found.isEmpty()) {
            found = productRepository.findByProductUid(trimmed)
                    .or(() -> productRepository.findByProductUid(trimmed.toUpperCase()));
        }
        if (found.isEmpty()) {
            found = productRepository.findByProductionOrderNumber(trimmed)
                    .or(() -> productRepository.findByProductionOrderNumber(trimmed.toUpperCase()));
        }
        if (found.isEmpty()) {
            List<FinishedProduct> byPanel = productRepository.findByPanelNumberOrderByCreatedAtDesc(trimmed);
            if (!byPanel.isEmpty()) {
                found = Optional.of(byPanel.get(0));
            }
        }
        if (found.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                    "No product traceability record found for: " + trimmed);
        }

        FinishedProduct fp = found.get();
        TraceabilityLookupLog log = new TraceabilityLookupLog();
        log.setMainQrId(fp.getMainQrId());
        log.setProductUid(fp.getProductUid());
        log.setLookedUpBy(actor != null ? actor : "SYSTEM");
        lookupLogRepository.save(log);

        return toResponse(fp, fetchQaHistorySafely(fp.getProductionOrderId()));
    }

    private String extractQrIdOrRaw(String input) {
        if (input == null) return "";
        String trimmed = input.trim();
        Matcher m = MAIN_QR_PATTERN.matcher(trimmed);
        if (m.find()) {
            return m.group(1).toUpperCase();
        }
        return trimmed;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getByPanelNumber(String panelNumber) {
        String trimmed = panelNumber != null ? panelNumber.trim() : "";
        if (trimmed.isEmpty()) return List.of();
        return productRepository.findByPanelNumberOrderByCreatedAtDesc(trimmed).stream()
                .map(fp -> toResponse(fp, fetchQaHistorySafely(fp.getProductionOrderId())))
                .toList();
    }

    public byte[] generatePdfReport(String productUid) {
        FinishedProduct fp = findProductByUid(productUid);
        return pdfGenerator.generatePdf(fp, fetchQaHistorySafely(fp.getProductionOrderId()));
    }

    public byte[] generateFinalStickerPdf(String productUid) {
        FinishedProduct fp = findProductByUid(productUid);
        return pdfGenerator.generateFinalStickerPdf(fp);
    }

    public record PublicPdfReport(String filename, byte[] pdfBytes) {}

    @Transactional
    public PublicPdfReport generatePublicPdfByQrId(String mainQrId) {
        String candidate = extractQrIdOrRaw(mainQrId);
        FinishedProduct fp = productRepository.findByMainQrId(candidate)
                .or(() -> productRepository.findByProductUid(candidate))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QR_NOT_FOUND",
                        "Final Product QR ID not recognised: " + mainQrId));

        TraceabilityLookupLog log = new TraceabilityLookupLog();
        log.setMainQrId(fp.getMainQrId());
        log.setProductUid(fp.getProductUid());
        log.setLookedUpBy("QR_PDF_SCAN");
        lookupLogRepository.save(log);

        byte[] pdfBytes = pdfGenerator.generatePdf(fp, fetchQaHistorySafely(fp.getProductionOrderId()));
        return new PublicPdfReport("Traceability-" + fp.getProductUid() + ".pdf", pdfBytes);
    }

    @Transactional(readOnly = true)
    public byte[] generateExcelReport(String productUid) {
        FinishedProduct fp = findProductByUid(productUid);
        return excelGenerator.generateExcel(fp);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getSummary() {
        List<FinishedProduct> all = productRepository.findAllByOrderByCreatedAtDesc();
        long totalLinks = all.stream().mapToLong(p -> p.getGenealogyLinks().size()).sum();
        long deliveredCount = all.stream().filter(p -> "DELIVERED".equalsIgnoreCase(p.getDeliveryStatus())).count();
        long replacementProductsCount = all.stream().filter(FinishedProduct::isHasReplacement).count();
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalFinishedProducts", all.size());
        summary.put("deliveredProducts", deliveredCount);
        summary.put("replacementProducts", replacementProductsCount);
        summary.put("totalGenealogyLinks", totalLinks);
        summary.put("traceabilityLookupCount", lookupLogRepository.count());
        summary.put("recentLookups", lookupLogRepository.findTop50ByOrderByLookedUpAtDesc());
        return summary;
    }

    private FinishedProduct findProductByUid(String productUid) {
        return productRepository.findByProductUid(productUid.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Finished product serial number not found: " + productUid));
    }

    private List<QaInspectionInfo> fetchQaHistorySafely(Long orderId) {
        try {
            return integrationClient.getOrderInspections(orderId);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String generateUniqueMainQrId() {
        String candidate;
        do {
            candidate = "UT-FP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        } while (productRepository.existsByMainQrId(candidate));
        return candidate;
    }

    private String generateUniqueSerialNumber(String prefix, String year) {
        long seq = productRepository.count() + 1;
        String candidate;
        do {
            candidate = prefix + "-" + year + "-" + String.format("%05d", seq);
            seq++;
        } while (productRepository.existsByProductUid(candidate));
        return candidate;
    }

    private void saveAuditLocal(
            String userId, String role, String dept, String action,
            String prevStatus, String newStatus, String requestNo,
            String serialNo, String panelNo, String details) {
        if (auditEventRepository == null) return;
        try {
            EnterpriseAuditEvent ev = new EnterpriseAuditEvent();
            ev.setUserId(userId != null ? userId : "SYSTEM");
            ev.setUserRole(role);
            ev.setDepartment(dept);
            ev.setAction(action);
            ev.setPreviousStatus(prevStatus);
            ev.setNewStatus(newStatus);
            ev.setRequestNumber(requestNo);
            ev.setProductSerialNumber(serialNo);
            ev.setPanelNumber(panelNo);
            ev.setDetails(details);
            auditEventRepository.save(ev);
        } catch (Exception ignored) {}
    }

    private Instant parseDeliveryDate(String raw) {
        if (raw == null || raw.isBlank()) return Instant.now();
        String s = raw.trim();
        try {
            if (s.length() == 10) {
                return LocalDate.parse(s).atStartOfDay().toInstant(ZoneOffset.UTC);
            }
            return Instant.parse(s);
        } catch (Exception ex) {
            return Instant.now();
        }
    }

    private String strOr(Object v, String fallback) {
        if (v == null) return fallback;
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? fallback : s;
    }

    private String strOrNull(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : s;
    }

    private Map<String, Object> toSummaryResponse(FinishedProduct fp) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", fp.getId());
        map.put("productUid", fp.getProductUid());
        map.put("serialNumber", fp.getProductUid());
        map.put("productNumber", fp.getProductNumber());
        map.put("panelNumber", fp.getPanelNumber());
        map.put("plantNumber", fp.getPlantNumber());
        map.put("productionOrderId", fp.getProductionOrderId());
        map.put("productionOrderNumber", fp.getProductionOrderNumber());
        map.put("bomNumber", fp.getBomNumber());
        map.put("bomRevision", fp.getBomRevision());
        map.put("mainQrId", fp.getMainQrId());
        String finalQrPayload = qrPayloadBuilder.buildPayload(fp);
        map.put("finalQrText", finalQrPayload);
        map.put("mainQrBase64", qrCodeUtil.generateQRCodeBase64(finalQrPayload));
        map.put("qaStatus", fp.getQaStatus());
        map.put("latestInspectionNumber", fp.getLatestInspectionNumber());
        map.put("releaseStatus", fp.getReleaseStatus());
        map.put("releasedBy", fp.getReleasedBy());
        map.put("storeRequestNumber", fp.getStoreRequestNumber());
        map.put("storeIssuedBy", fp.getStoreIssuedBy());
        map.put("storeIssuedAt", fp.getStoreIssuedAt());
        map.put("deliveryStatus", fp.getDeliveryStatus() != null ? fp.getDeliveryStatus() : "NOT_DELIVERED");
        map.put("deliveryDate", fp.getDeliveryDate());
        map.put("customerName", fp.getCustomerName());
        map.put("deliveryReferenceNumber", fp.getDeliveryReferenceNumber());
        map.put("deliveredBy", fp.getDeliveredBy());
        map.put("deliveryRecordedAt", fp.getDeliveryRecordedAt());
        map.put("hasReplacement", fp.isHasReplacement());
        map.put("latestReplacementAt", fp.getLatestReplacementAt());
        map.put("replacementCount", fp.getReplacements().size());
        map.put("createdAt", fp.getCreatedAt());
        map.put("componentCount", fp.getGenealogyLinks().size());
        return map;
    }

    private Map<String, Object> toResponse(FinishedProduct fp, List<QaInspectionInfo> qaHistory) {
        Map<String, Object> map = toSummaryResponse(fp);
        map.put("bomId", fp.getBomId());
        map.put("productionStartedAt", fp.getProductionStartedAt());
        map.put("productionCompletedAt", fp.getProductionCompletedAt());
        map.put("productionOperator", fp.getProductionOperator());
        map.put("qaInspector", fp.getQaInspector());
        map.put("qaInspectedAt", fp.getQaInspectedAt());
        map.put("genealogyLinks", fp.getGenealogyLinks());
        map.put("replacements", fp.getReplacements());
        map.put("events", fp.getEvents());
        map.put("qaHistory", qaHistory);
        return map;
    }

    private Instant parseInstant(Object value) {
        if (value == null) {
            return Instant.now();
        }
        try {
            return Instant.parse(value.toString());
        } catch (Exception ex) {
            return Instant.now();
        }
    }
}
