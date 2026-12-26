package com.unitech.production.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.unitech.production.client.ProductionIntegrationClient;
import com.unitech.production.client.ProductionIntegrationClient.BomInfo;
import com.unitech.production.client.ProductionIntegrationClient.BomItemInfo;
import com.unitech.production.client.ProductionIntegrationClient.QrLookupInfo;
import com.unitech.production.client.ProductionIntegrationClient.StoreOrderIssueSummary;
import com.unitech.production.dto.CreateProductionOrderRequest;
import com.unitech.production.dto.ReasonRequest;
import com.unitech.production.dto.ScanComponentRequest;
import com.unitech.production.dto.StationAllocationRequest;
import com.unitech.production.dto.UpdateProductionOrderRequest;
import com.unitech.production.entity.ComponentAssignment;
import com.unitech.production.entity.OrderStationStatus;
import com.unitech.production.entity.ProductionEvent;
import com.unitech.production.entity.ProductionOrder;
import com.unitech.production.entity.ProductionOrderLine;
import com.unitech.production.entity.Station;
import com.unitech.production.exception.ApiException;
import com.unitech.production.repository.ComponentAssignmentRepository;
import com.unitech.production.repository.ProductionEventRepository;
import com.unitech.production.repository.ProductionOrderRepository;
import com.unitech.production.repository.StationRepository;

import tools.jackson.databind.ObjectMapper;

@Service
public class ProductionService {

    private static final Set<String> SCAN_ALLOWED_STATUSES = Set.of(
            "MATERIAL_ISSUED", "MATERIAL_RECEIVED", "IN_PRODUCTION", "IN_PROGRESS", "ASSEMBLY_IN_PROGRESS", "REWORK", "RELEASED");
    private static final Set<String> QA_SYNC_STATUSES = Set.of(
            "WAITING_FOR_QUALITY", "INSPECTION_IN_PROGRESS", "APPROVED", "REJECTED",
            "QA_PENDING", "QA_PASS", "QA_FAIL", "HOLD", "REWORK", "RELEASED_TO_FINAL");
    private static final Set<String> LOCKED_AFTER_ASSEMBLY = Set.of(
            "WAITING_FOR_QUALITY", "INSPECTION_IN_PROGRESS", "APPROVED",
            "QA_PENDING", "QA_PASS", "RELEASED_TO_FINAL", "COMPLETED", "CANCELLED");
    private static final List<String> SINGLE_REQUEST_LOCK_STATUSES = List.of(
            "DRAFT", "BOM_UPLOADED", "WAITING_FOR_STORE", "STORE_PENDING", "MATERIAL_PICKING");

    private final ProductionOrderRepository orderRepository;
    private final ComponentAssignmentRepository assignmentRepository;
    private final ProductionEventRepository eventRepository;
    private final ProductionEventService eventService;
    private final ProductionIntegrationClient integrationClient;
    private final StationRepository stationRepository;
    private final ObjectMapper objectMapper;

    public ProductionService(
            ProductionOrderRepository orderRepository,
            ComponentAssignmentRepository assignmentRepository,
            ProductionEventRepository eventRepository,
            ProductionEventService eventService,
            ProductionIntegrationClient integrationClient,
            ObjectMapper objectMapper) {
        this(orderRepository, assignmentRepository, eventRepository, eventService,
                integrationClient, null, objectMapper);
    }

    @Autowired
    public ProductionService(
            ProductionOrderRepository orderRepository,
            ComponentAssignmentRepository assignmentRepository,
            ProductionEventRepository eventRepository,
            ProductionEventService eventService,
            ProductionIntegrationClient integrationClient,
            StationRepository stationRepository,
            ObjectMapper objectMapper) {
        this.orderRepository = orderRepository;
        this.assignmentRepository = assignmentRepository;
        this.eventRepository = eventRepository;
        this.eventService = eventService;
        this.integrationClient = integrationClient;
        this.stationRepository = stationRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ProductionOrder createOrder(CreateProductionOrderRequest req, String actor) {
        if (req.getBomId() == null && (req.getBomNumber() == null || req.getBomNumber().isBlank())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Either bomId or bomNumber is required");
        }

        if (Boolean.TRUE.equals(req.getAutoRequest()) && req.getBomId() != null) {
            List<ProductionOrder> existingForBom = orderRepository.findByBomId(req.getBomId());
            if (!existingForBom.isEmpty()) {
                return existingForBom.get(0);
            }
        }

        BomInfo bom = integrationClient.getBomByIdOrNumber(req.getBomId(), req.getBomNumber());
        if (!"ACTIVE".equalsIgnoreCase(bom.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_OPEN",
                    "Production order can only be created from an ACTIVE BOM (current: " + bom.status() + ")");
        }
        if (bom.items() == null || bom.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "BOM has no component items: " + bom.bomNumber());
        }

        String datePart = DateTimeFormatter.BASIC_ISO_DATE.format(LocalDate.now(ZoneOffset.UTC));
        String orderNumber = (req.getOrderNumber() != null && !req.getOrderNumber().isBlank())
                ? req.getOrderNumber().trim()
                : "REQ-" + datePart + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        if (orderRepository.existsByOrderNumber(orderNumber)) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                    "Request number already exists: " + orderNumber);
        }

        BigDecimal plannedQty = req.getPlannedQty() != null && req.getPlannedQty().compareTo(BigDecimal.ZERO) > 0
                ? req.getPlannedQty()
                : BigDecimal.ONE;

        assertNoOpenOrStoreRequest(null);
        boolean requestFromStore = Boolean.TRUE.equals(req.getRequestFromStore());
        boolean autoRequest = Boolean.TRUE.equals(req.getAutoRequest());
        boolean releaseNow = req.getReleaseImmediately() == null || req.getReleaseImmediately();
        String panelNumber = !isBlank(req.getPanelNumber()) ? req.getPanelNumber().trim() : bom.panelNumber();
        if (orderRepository.existsByPanelNumberIgnoreCase(panelNumber)) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_PANEL",
                    "Panel Number '" + panelNumber + "' already exists. Enter a unique Panel Number.");
        }

        String initialStatus;
        if (requestFromStore) {
            initialStatus = "WAITING_FOR_STORE";
        } else if (autoRequest) {
            initialStatus = "BOM_UPLOADED";
        } else if (releaseNow) {
            initialStatus = "RELEASED";
        } else {
            initialStatus = "DRAFT";
        }

        ProductionOrder order = new ProductionOrder();
        order.setOrderNumber(orderNumber);
        order.setProductNumber(bom.productNumber());
        order.setPanelNumber(panelNumber);
        order.setPlantNumber(bom.plantNumber() != null && !bom.plantNumber().isBlank() ? bom.plantNumber() : "1000");
        order.setBomId(bom.id());
        order.setBomNumber(bom.bomNumber());
        order.setBomRevision(bom.revision());
        order.setPlannedQty(plannedQty);
        order.setStatus(initialStatus);
        order.setAssignedOperator(req.getAssignedOperator());
        order.setCreatedBy(actor);
        if (requestFromStore) {
            order.setStoreSubmittedAt(Instant.now());
        }
        try {
            order.setBomSnapshotJson(objectMapper.writeValueAsString(bom));
        } catch (Exception ignored) {
            order.setBomSnapshotJson("{}");
        }

        for (BomItemInfo item : bom.items()) {
            ProductionOrderLine line = new ProductionOrderLine();
            line.setBomItemId(item.id());
            line.setItemNumber(item.itemNumber());
            line.setComponentNumber(item.componentNumber());
            line.setDescription(item.description());
            line.setRequiredQty(item.quantity().multiply(plannedQty));
            line.setAssignedQty(BigDecimal.ZERO);
            line.setUnit(item.unit());
            line.setQrCodeId(item.qrCodeId());
            line.setBatchQr(item.batchQr());
            line.setAssigned(false);
            order.addLine(line);
        }

        ProductionOrder saved = orderRepository.save(order);
        String evType = requestFromStore ? "STORE_MATERIAL_REQUESTED"
                : (autoRequest ? "REQUEST_AUTO_GENERATED" : (releaseNow ? "ORDER_RELEASED" : "ORDER_CREATED"));
        eventService.recordEvent(saved.getId(), saved.getOrderNumber(),
                evType, actor,
                "Generated Request " + saved.getOrderNumber() + " from BOM " + saved.getBomNumber()
                        + " (" + saved.getLines().size() + " physical child parts)");
        integrationClient.emitAuditEvent(evType, "DRAFT", initialStatus,
                saved.getOrderNumber(), null, saved.getPanelNumber(),
                "Generated Request " + saved.getOrderNumber() + " (" + saved.getLines().size() + " serialized parts)");
        return saved;
    }

    @Transactional
    public ProductionOrder sendToStore(Long id, String remarks, String actor) {
        ProductionOrder order = getOrderById(id);
        if (!Set.of("BOM_UPLOADED", "DRAFT").contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_OPEN",
                    "Request " + order.getOrderNumber() + " cannot be sent to Store from status " + order.getStatus());
        }
        assertNoActiveStoreRequest(order.getId());
        String prev = order.getStatus();
        order.setStatus("WAITING_FOR_STORE");
        order.setStoreSubmittedAt(Instant.now());
        ProductionOrder saved = orderRepository.save(order);

        integrationClient.createStoreRequest(saved.getId(),
                remarks != null && !remarks.isBlank() ? remarks.trim() : "Material request for Panel " + saved.getPanelNumber());
        eventService.recordEvent(saved.getId(), saved.getOrderNumber(), "STORE_MATERIAL_REQUESTED", actor,
                "Request sent to Store department (WAITING_FOR_STORE)");
        integrationClient.emitAuditEvent("REQUEST_SENT_TO_STORE", prev, "WAITING_FOR_STORE",
                saved.getOrderNumber(), null, saved.getPanelNumber(),
                "Material request submitted to Store department");
        return saved;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getActiveRequestLock() {
        List<ProductionOrder> openOrders = orderRepository.findByStatusInOrderByCreatedAtAscIdAsc(
                SINGLE_REQUEST_LOCK_STATUSES);
        Map<String, Object> res = new LinkedHashMap<>();
        if (openOrders == null || openOrders.isEmpty()) {
            res.put("locked", false);
            return res;
        }
        ProductionOrder active = openOrders.get(0);
        boolean atStore = Set.of("WAITING_FOR_STORE", "STORE_PENDING", "MATERIAL_PICKING")
                .contains(active.getStatus());
        res.put("locked", true);
        res.put("orderId", active.getId());
        res.put("orderNumber", active.getOrderNumber());
        res.put("panelNumber", active.getPanelNumber());
        res.put("status", active.getStatus());
        res.put("atStore", atStore);
        res.put("message", buildLockMessage(active, atStore));
        return res;
    }

    private String buildLockMessage(ProductionOrder active, boolean atStore) {
        if (atStore) {
            return "Store already has Request " + active.getOrderNumber()
                    + " (Panel " + active.getPanelNumber()
                    + "). Wait until Store returns it before uploading a new BOM.";
        }
        return "Request " + active.getOrderNumber()
                + " (Panel " + active.getPanelNumber()
                + ") is pending. Send it to Store (or delete it) before uploading a new BOM.";
    }

    private void assertNoOpenOrStoreRequest(Long excludeOrderId) {
        List<ProductionOrder> openOrders = orderRepository.findByStatusInOrderByCreatedAtAscIdAsc(
                SINGLE_REQUEST_LOCK_STATUSES);
        if (openOrders == null || openOrders.isEmpty()) {
            return;
        }
        for (ProductionOrder active : openOrders) {
            if (excludeOrderId == null || !excludeOrderId.equals(active.getId())) {
                boolean atStore = Set.of("WAITING_FOR_STORE", "STORE_PENDING", "MATERIAL_PICKING")
                        .contains(active.getStatus());
                throw new ApiException(HttpStatus.CONFLICT, "STORE_BUSY", buildLockMessage(active, atStore));
            }
        }
    }

    private void assertNoActiveStoreRequest(Long excludeOrderId) {
        List<ProductionOrder> activeAtStore = orderRepository.findByStatusInOrderByCreatedAtAscIdAsc(
                List.of("WAITING_FOR_STORE", "STORE_PENDING", "MATERIAL_PICKING"));
        if (activeAtStore == null || activeAtStore.isEmpty()) {
            return;
        }
        for (ProductionOrder active : activeAtStore) {
            if (excludeOrderId == null || !excludeOrderId.equals(active.getId())) {
                throw new ApiException(HttpStatus.CONFLICT, "STORE_BUSY",
                        "Store already has active Request " + active.getOrderNumber()
                                + " (Panel " + active.getPanelNumber()
                                + "). Wait until Store completes and returns it before sending another request.");
            }
        }
    }

    @Transactional
    public ProductionOrder configureOrderQrModes(Long id, Map<String, Object> body, String actor) {
        ProductionOrder order = getOrderById(id);
        if (!Set.of("BOM_UPLOADED", "DRAFT").contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_OPEN",
                    "Cannot update QR modes after Request has been sent to Store (status: " + order.getStatus() + ")");
        }
        BomInfo updatedBom = integrationClient.configureBomQrModes(order.getBomId(), body);

        Map<String, Boolean> batchByQr = new LinkedHashMap<>();
        if (updatedBom.items() != null) {
            for (BomItemInfo bi : updatedBom.items()) {
                batchByQr.put(bi.qrCodeId(), bi.batchQr());
            }
        }
        for (ProductionOrderLine line : order.getLines()) {
            Boolean flag = batchByQr.get(line.getQrCodeId());
            if (flag != null) {
                line.setBatchQr(flag);
            }
        }
        try {
            order.setBomSnapshotJson(objectMapper.writeValueAsString(updatedBom));
        } catch (Exception ignored) {
            // keep existing snapshot
        }

        ProductionOrder saved = orderRepository.save(order);
        eventService.recordEvent(saved.getId(), saved.getOrderNumber(), "QR_MODE_UPDATED", actor,
                "Updated QR duplication flags (" + saved.getLines().size() + " BOM item(s))");
        return saved;
    }

    @Transactional
    public ProductionOrder markStoreCompleted(Long id, String requestNumber, String actor) {
        ProductionOrder order = getOrderById(id);
        if (!Set.of("WAITING_FOR_STORE", "STORE_PENDING", "MATERIAL_PICKING", "RELEASED", "DRAFT", "BOM_UPLOADED")
                .contains(order.getStatus())) {
            return order;
        }
        String prev = order.getStatus();
        order.setStatus("MATERIAL_ISSUED");
        order.setStoreRequestNumber(isBlank(requestNumber) ? order.getOrderNumber() : requestNumber.trim());
        order.setStoreCompletedBy(actor);
        order.setStoreCompletedAt(Instant.now());
        ProductionOrder saved = orderRepository.save(order);
        eventService.recordEvent(saved.getId(), saved.getOrderNumber(), "STORE_HANDOVER_COMPLETED", actor,
                "All store materials checked & issued (" + saved.getStoreRequestNumber() + ")");
        integrationClient.emitAuditEvent("MATERIAL_ISSUED", prev, "MATERIAL_ISSUED",
                saved.getOrderNumber(), null, saved.getPanelNumber(),
                "Store issued all materials under " + saved.getStoreRequestNumber());
        return saved;
    }

    @Transactional
    public ProductionOrder receiveMaterial(Long id, String actor) {
        ProductionOrder order = getOrderById(id);
        if ("MATERIAL_RECEIVED".equals(order.getStatus())) {
            return order;
        }
        if (!"MATERIAL_ISSUED".equals(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_OPEN",
                    "Material receipt can only be confirmed after Store issues materials (current: " + order.getStatus() + ")");
        }
        String prev = order.getStatus();
        order.setStatus("MATERIAL_RECEIVED");
        order.setMaterialReceivedBy(actor);
        order.setMaterialReceivedAt(Instant.now());
        ProductionOrder saved = orderRepository.save(order);
        eventService.recordEvent(saved.getId(), saved.getOrderNumber(), "MATERIAL_RECEIVED", actor,
                "Production confirmed receipt of all Store-issued child parts");
        integrationClient.emitAuditEvent("MATERIAL_RECEIVED", prev, "MATERIAL_RECEIVED",
                saved.getOrderNumber(), null, saved.getPanelNumber(),
                "Production user " + actor + " confirmed material receipt");
        return saved;
    }

    @Transactional
    public ProductionOrder allocateStations(Long id, StationAllocationRequest req, String actor) {
        ProductionOrder order = getOrderById(id);
        if (LOCKED_AFTER_ASSEMBLY.contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_LOCKED",
                    "Cannot change station allocations after panel moved to Quality or Completed.");
        }

        List<Station> activeStations = stationRepository != null
                ? stationRepository.findByActiveTrueOrderBySequenceOrderAscIdAsc()
                : List.of();
        if (activeStations.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "No active stations found. Create at least one assembly station first.");
        }

        Map<Long, Station> stationById = new LinkedHashMap<>();
        for (Station s : activeStations) {
            stationById.put(s.getId(), s);
        }

        if (req.isAutoDistribute()) {
            List<ProductionOrderLine> unconsumed = order.getLines().stream()
                    .filter(l -> !l.isAssigned())
                    .toList();
            int total = unconsumed.size();
            int stCount = activeStations.size();
            for (int i = 0; i < total; i++) {
                int stIdx = Math.min(stCount - 1, (i * stCount) / Math.max(1, total));
                Station target = activeStations.get(stIdx);
                ProductionOrderLine line = unconsumed.get(i);
                line.setAllocatedStationId(target.getId());
                line.setAllocatedStationName(target.getStationName());
            }
        }

        if (req.getComponentAllocations() != null) {
            for (StationAllocationRequest.ComponentAllocation ca : req.getComponentAllocations()) {
                Station target = resolveTargetStation(ca.getStationId(), stationById);
                for (ProductionOrderLine line : order.getLines()) {
                    if (line.getComponentNumber().equalsIgnoreCase(ca.getComponentNumber().trim())) {
                        if (line.isAssigned() && !target.getId().equals(line.getAllocatedStationId())) {
                            throw new ApiException(HttpStatus.CONFLICT, "PART_ALREADY_USED",
                                    "Cannot reallocate already consumed child part " + line.getQrCodeId());
                        }
                        line.setAllocatedStationId(target.getId());
                        line.setAllocatedStationName(target.getStationName());
                    }
                }
            }
        }

        if (req.getLineAllocations() != null) {
            for (StationAllocationRequest.LineAllocation la : req.getLineAllocations()) {
                Station target = resolveTargetStation(la.getStationId(), stationById);
                ProductionOrderLine line = order.getLines().stream()
                        .filter(l -> l.getId().equals(la.getLineId()))
                        .findFirst()
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                                "Order line not found: " + la.getLineId()));
                if (line.isAssigned() && !target.getId().equals(line.getAllocatedStationId())) {
                    throw new ApiException(HttpStatus.CONFLICT, "PART_ALREADY_USED",
                            "Cannot reallocate already consumed child part " + line.getQrCodeId());
                }
                line.setAllocatedStationId(target.getId());
                line.setAllocatedStationName(target.getStationName());
            }
        }

        syncStationStatuses(order, req.getStationOperators());
        ProductionOrder saved = orderRepository.save(order);
        eventService.recordEvent(saved.getId(), saved.getOrderNumber(), "STATION_ALLOCATED", actor,
                "Updated station-wise child part allocation for " + saved.getPanelNumber());
        integrationClient.emitAuditEvent("STATION_ALLOCATED", saved.getStatus(), saved.getStatus(),
                saved.getOrderNumber(), null, saved.getPanelNumber(),
                "Updated station allocation across " + saved.getStationStatuses().size() + " station(s)");
        return saved;
    }

    @Transactional
    public ProductionOrder assignStationOperator(Long orderId, Long stationId, String operatorName, String actor) {
        ProductionOrder order = getOrderById(orderId);
        if (LOCKED_AFTER_ASSEMBLY.contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_LOCKED",
                    "Cannot change station operator after submission to Quality.");
        }
        OrderStationStatus target = order.getStationStatuses().stream()
                .filter(s -> s.getStationId().equals(stationId))
                .findFirst()
                .orElseGet(() -> {
                    Station st = stationRepository.findById(stationId)
                            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                                    "Station not found: " + stationId));
                    OrderStationStatus oss = new OrderStationStatus();
                    oss.setStationId(st.getId());
                    oss.setStationName(st.getStationName());
                    oss.setStatus("PENDING");
                    order.addStationStatus(oss);
                    return oss;
                });
        target.setAssignedOperator(operatorName != null ? operatorName.trim() : null);
        return orderRepository.save(order);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> validatePartForStation(Long orderId, String rawQrCodeId, Long stationId) {
        ProductionOrder order = getOrderById(orderId);
        String qrCodeId = rawQrCodeId != null ? rawQrCodeId.trim() : "";
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("qrCodeId", qrCodeId);
        resp.put("orderNumber", order.getOrderNumber());
        resp.put("panelNumber", order.getPanelNumber());

        if (qrCodeId.isBlank()) {
            resp.put("valid", false);
            resp.put("errorCode", "VALIDATION_ERROR");
            resp.put("message", "Please enter a Child Part ID.");
            return resp;
        }

        ProductionOrderLine targetLine = order.getLines().stream()
                .filter(l -> l.getQrCodeId().equalsIgnoreCase(qrCodeId))
                .findFirst()
                .orElse(null);

        if (targetLine == null) {
            resp.put("valid", false);
            resp.put("errorCode", "QR_WRONG_BOM");
            resp.put("message", "Child Part ID '" + qrCodeId + "' does not belong to Request "
                    + order.getOrderNumber() + " (Panel " + order.getPanelNumber() + ").");
            return resp;
        }

        resp.put("lineId", targetLine.getId());
        resp.put("itemNumber", targetLine.getItemNumber());
        resp.put("componentNumber", targetLine.getComponentNumber());
        resp.put("description", targetLine.getDescription());
        resp.put("quantity", targetLine.getRequiredQty());
        resp.put("unit", targetLine.getUnit());
        resp.put("allocatedStationId", targetLine.getAllocatedStationId());
        resp.put("allocatedStationName", targetLine.getAllocatedStationName());
        resp.put("alreadyAssigned", targetLine.isAssigned());

        if (targetLine.isAssigned() || assignmentRepository.existsByQrCodeIdAndStatus(targetLine.getQrCodeId(), "ASSIGNED")) {
            resp.put("valid", false);
            resp.put("errorCode", "QR_ALREADY_ASSIGNED");
            resp.put("message", "Child Part '" + targetLine.getQrCodeId() + "' has already been consumed (Station: "
                    + targetLine.getStationName() + "). Duplicate consumption is blocked.");
            return resp;
        }

        if (targetLine.getAllocatedStationId() != null
                && stationId != null
                && !targetLine.getAllocatedStationId().equals(stationId)) {
            resp.put("valid", false);
            resp.put("errorCode", "WRONG_STATION");
            resp.put("message", "Child Part '" + targetLine.getQrCodeId() + "' is assigned to "
                    + targetLine.getAllocatedStationName() + ", not the active station.");
            return resp;
        }

        String stLabel = targetLine.getAllocatedStationName() != null ? targetLine.getAllocatedStationName() : "selected station";
        resp.put("valid", true);
        resp.put("batchQr", targetLine.isBatchQr());
        resp.put("message", "Verified for consumption at " + stLabel);
        return resp;
    }

    @Transactional(readOnly = true)
    public List<ProductionOrder> getOrders(String status, String panelNumber, String bomNumber) {
        return orderRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(o -> isBlank(status) || o.getStatus().equalsIgnoreCase(status.trim()))
                .filter(o -> isBlank(panelNumber) || o.getPanelNumber().equalsIgnoreCase(panelNumber.trim()))
                .filter(o -> isBlank(bomNumber) || o.getBomNumber().equalsIgnoreCase(bomNumber.trim()))
                .toList();
    }

    @Transactional(readOnly = true)
    public ProductionOrder getOrderById(Long id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Production order not found: " + id));
    }

    @Transactional(readOnly = true)
    public List<ProductionOrder> getOrdersByBomId(Long bomId) {
        return orderRepository.findByBomId(bomId);
    }

    @Transactional
    public ProductionOrder updateOrder(Long id, UpdateProductionOrderRequest req, String actor) {
        ProductionOrder order = getOrderById(id);
        if (LOCKED_AFTER_ASSEMBLY.contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_LOCKED",
                    "Cannot edit panel after it has been submitted to Quality or Completed (status: " + order.getStatus() + ").");
        }
        String nextPanel = !isBlank(req.getPanelNumber()) ? req.getPanelNumber().trim() : order.getPanelNumber();
        String nextRev = !isBlank(req.getBomRevision()) ? req.getBomRevision().trim() : order.getBomRevision();

        if (Set.of("WAITING_FOR_STORE", "STORE_PENDING").contains(order.getStatus())) {
            integrationClient.updateStoreRequestByOrder(order.getId(), nextPanel, nextRev, req.getRemarks());
        }

        order.setPanelNumber(nextPanel);
        order.setBomRevision(nextRev);
        if (req.getAssignedOperator() != null) {
            order.setAssignedOperator(req.getAssignedOperator().trim());
        }
        ProductionOrder saved = orderRepository.save(order);
        eventService.recordEvent(saved.getId(), saved.getOrderNumber(), "ORDER_UPDATED", actor,
                "Updated panel=" + saved.getPanelNumber() + ", rev=" + saved.getBomRevision());
        return saved;
    }

    @Transactional
    public Long deleteOrder(Long id, String actor) {
        ProductionOrder order = getOrderById(id);
        Long bomId = order.getBomId();
        if (LOCKED_AFTER_ASSEMBLY.contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_LOCKED",
                    "Cannot delete Panel " + order.getPanelNumber() + ": already submitted to Quality or Finalized.");
        }
        long scannedCount = order.getLines().stream().filter(ProductionOrderLine::isAssigned).count();
        if (scannedCount > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "PRODUCTION_IN_PROGRESS",
                    "Cannot delete Panel " + order.getPanelNumber() + ": assembly has already started ("
                            + scannedCount + " / " + order.getLines().size() + " parts scanned).");
        }
        if (Set.of("WAITING_FOR_STORE", "STORE_PENDING", "MATERIAL_PICKING").contains(order.getStatus())) {
            integrationClient.deleteStoreRequestByOrder(order.getId());
        } else if (!isBlank(order.getStoreRequestNumber())) {
            throw new ApiException(HttpStatus.CONFLICT, "STORE_HANDOVER_COMPLETED",
                    "Cannot delete Panel " + order.getPanelNumber() + ": materials already issued by Store.");
        }
        assignmentRepository.deleteByProductionOrderId(id);
        eventRepository.deleteByOrderId(id);
        orderRepository.delete(order);
        orderRepository.flush();
        integrationClient.emitAuditEvent("REQUEST_DELETED", order.getStatus(), "DELETED",
                order.getOrderNumber(), null, order.getPanelNumber(),
                "Deleted request " + order.getOrderNumber());
        return bomId;
    }

    public void cleanupUnusedBom(Long bomId) {
        integrationClient.deleteBomBestEffort(bomId);
    }

    @Transactional
    public ProductionOrder releaseOrder(Long id, String actor) {
        ProductionOrder order = getOrderById(id);
        if (!"DRAFT".equals(order.getStatus()) && !"BOM_UPLOADED".equals(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_OPEN",
                    "Only DRAFT/BOM_UPLOADED orders can be released (current: " + order.getStatus() + ")");
        }
        order.setStatus("RELEASED");
        ProductionOrder saved = orderRepository.save(order);
        eventService.recordEvent(saved.getId(), saved.getOrderNumber(), "ORDER_RELEASED", actor, "Order released");
        return saved;
    }

    @Transactional
    public ProductionOrder startOrder(Long id, String actor) {
        ProductionOrder order = getOrderById(id);
        if (!Set.of("RELEASED", "MATERIAL_ISSUED", "IN_PRODUCTION", "REWORK").contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_OPEN",
                    "Order cannot be started from status " + order.getStatus());
        }
        String prev = order.getStatus();
        order.setStatus("ASSEMBLY_IN_PROGRESS");
        if (order.getStartedAt() == null) {
            order.setStartedAt(Instant.now());
        }
        if (isBlank(order.getAssignedOperator())) {
            order.setAssignedOperator(actor);
        }
        ProductionOrder saved = orderRepository.save(order);
        eventService.recordEvent(saved.getId(), saved.getOrderNumber(), "ORDER_STARTED", actor,
                "Assembly started by " + actor);
        integrationClient.emitAuditEvent("ASSEMBLY_STARTED", prev, "ASSEMBLY_IN_PROGRESS",
                saved.getOrderNumber(), null, saved.getPanelNumber(),
                "Started assembly scanning");
        return saved;
    }

    @Transactional
    public ComponentAssignment scanComponent(Long orderId, ScanComponentRequest req, String actor) {
        String qrCodeId = req.getQrCodeId().trim();
        if (!isBlank(req.getIdempotencyKey())) {
            var existing = assignmentRepository.findByIdempotencyKey(req.getIdempotencyKey().trim());
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        ProductionOrder order = orderRepository.findByIdForUpdate(orderId)
                .orElseGet(() -> getOrderById(orderId));
        if (!SCAN_ALLOWED_STATUSES.contains(order.getStatus())) {
            eventService.recordEvent(order.getId(), order.getOrderNumber(), "SCAN_REJECTED", actor,
                    "QR " + qrCodeId + " rejected: order status is " + order.getStatus());
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_OPEN",
                    "Request " + order.getOrderNumber() + " is not open for station scanning (status: " + order.getStatus() + ")");
        }

        QrLookupInfo qrInfo;
        try {
            qrInfo = integrationClient.lookupQrCode(qrCodeId);
        } catch (ApiException ex) {
            eventService.recordEvent(order.getId(), order.getOrderNumber(), "SCAN_REJECTED", actor,
                    "QR " + qrCodeId + " rejected: " + ex.getMessage());
            throw ex;
        }

        ProductionOrderLine targetLine = order.getLines().stream()
                .filter(l -> l.getQrCodeId().equalsIgnoreCase(qrInfo.qrCodeId()))
                .findFirst()
                .orElse(null);

        if (targetLine == null || !order.getBomNumber().equals(qrInfo.bomNumber())) {
            eventService.recordEvent(order.getId(), order.getOrderNumber(), "SCAN_REJECTED", actor,
                    "QR " + qrCodeId + " belongs to BOM " + qrInfo.bomNumber() + ", not Request BOM " + order.getBomNumber());
            throw new ApiException(HttpStatus.CONFLICT, "QR_WRONG_BOM",
                    "Scanned QR " + qrCodeId + " does not belong to Request " + order.getOrderNumber()
                            + " (BOM " + order.getBomNumber() + ")");
        }

        if (targetLine.isAssigned()
                || assignmentRepository.existsByProductionOrderIdAndQrCodeIdAndStatus(orderId, targetLine.getQrCodeId(), "ASSIGNED")
                || assignmentRepository.existsByQrCodeIdAndStatus(targetLine.getQrCodeId(), "ASSIGNED")) {
            String prevOp = targetLine.getScannedBy();
            String prevSt = targetLine.getStationName();
            String consumedAt = (prevSt != null && !prevSt.isBlank() ? " at " + prevSt : "")
                    + (prevOp != null && !prevOp.isBlank() ? " by " + prevOp : "");
            eventService.recordEvent(order.getId(), order.getOrderNumber(), "SCAN_REJECTED", actor,
                    "Duplicate scan rejected for QR " + qrCodeId + consumedAt);
            throw new ApiException(HttpStatus.CONFLICT, "QR_ALREADY_ASSIGNED",
                    "Child Part QR " + targetLine.getQrCodeId() + " has already been scanned"
                            + consumedAt + " and cannot be consumed again.");
        }

        // Strict Station resolution & allocation enforcement
        Long resolvedStationId = req.getStationId();
        String resolvedStationName = !isBlank(req.getStationName()) ? req.getStationName().trim() : null;
        if (resolvedStationId != null && stationRepository != null) {
            Station st = stationRepository.findById(resolvedStationId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                            "Station not found: " + resolvedStationId));
            resolvedStationName = st.getStationName();
        }
        if (resolvedStationName == null) {
            resolvedStationName = "General";
        }

        if (targetLine.getAllocatedStationId() != null
                && (resolvedStationId == null || !targetLine.getAllocatedStationId().equals(resolvedStationId))) {
            eventService.recordEvent(order.getId(), order.getOrderNumber(), "SCAN_REJECTED", actor,
                    "Part " + qrCodeId + " rejected at " + resolvedStationName
                            + ": assigned to " + targetLine.getAllocatedStationName());
            throw new ApiException(HttpStatus.CONFLICT, "WRONG_STATION",
                    "Child Part " + qrCodeId + " is allocated to " + targetLine.getAllocatedStationName()
                            + ", not allowed at " + resolvedStationName + ".");
        }

        // Verify Store material issuing
        String resolvedStoreRef = order.getStoreRequestNumber();
        if (isBlank(resolvedStoreRef)) {
            StoreOrderIssueSummary issueSummary = integrationClient.getOrderIssues(orderId);
            BigDecimal netIssued = issueSummary.netIssuedByComponent()
                    .getOrDefault(targetLine.getComponentNumber(), BigDecimal.ZERO);

            BigDecimal alreadyAssignedForComponent = order.getLines().stream()
                    .filter(l -> l.isAssigned() && l.getComponentNumber().equalsIgnoreCase(targetLine.getComponentNumber()))
                    .map(ProductionOrderLine::getAssignedQty)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            BigDecimal neededTotal = alreadyAssignedForComponent.add(targetLine.getRequiredQty());
            if (netIssued.compareTo(neededTotal) < 0) {
                eventService.recordEvent(order.getId(), order.getOrderNumber(), "SCAN_REJECTED", actor,
                        "Insufficient issued material for " + targetLine.getComponentNumber()
                                + ": issued=" + netIssued + ", needed=" + neededTotal);
                throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                        "Store material issuing not completed yet for component " + targetLine.getComponentNumber());
            }
            resolvedStoreRef = issueSummary.latestIssueRefByComponent().get(targetLine.getComponentNumber());
        }

        String method = "MANUAL_ENTRY".equalsIgnoreCase(req.getMethod()) ? "MANUAL_ENTRY" : "QR_SCAN";
        String prevOrderStatus = order.getStatus();
        Instant scanNow = Instant.now();

        targetLine.setAssignedQty(targetLine.getRequiredQty());
        targetLine.setAssigned(true);
        targetLine.setStationId(resolvedStationId);
        targetLine.setStationName(resolvedStationName);
        targetLine.setConsumptionMethod(method);
        targetLine.setScannedBy(actor);
        targetLine.setScannedAt(scanNow);

        if (Set.of("MATERIAL_ISSUED", "MATERIAL_RECEIVED", "IN_PRODUCTION", "IN_PROGRESS", "RELEASED")
                .contains(order.getStatus())) {
            order.setStatus("ASSEMBLY_IN_PROGRESS");
            if (order.getStartedAt() == null) {
                order.setStartedAt(scanNow);
            }
        }

        for (OrderStationStatus oss : order.getStationStatuses()) {
            if (oss.getStationId().equals(resolvedStationId) && "PENDING".equals(oss.getStatus())) {
                oss.setStatus("IN_PROGRESS");
            }
        }
        orderRepository.save(order);

        ComponentAssignment assignment = new ComponentAssignment();
        assignment.setProductionOrderId(order.getId());
        assignment.setOrderNumber(order.getOrderNumber());
        assignment.setPanelNumber(order.getPanelNumber());
        assignment.setBomItemRef(targetLine.getBomItemId());
        assignment.setItemNumber(targetLine.getItemNumber());
        assignment.setQrCodeId(targetLine.getQrCodeId());
        assignment.setComponentNumber(targetLine.getComponentNumber());
        assignment.setComponentDescription(targetLine.getDescription());
        assignment.setAssignedQty(targetLine.getRequiredQty());
        assignment.setUnit(targetLine.getUnit());
        assignment.setStoreIssueRef(resolvedStoreRef);
        assignment.setStationId(resolvedStationId);
        assignment.setStationName(resolvedStationName);
        assignment.setConsumptionMethod(method);
        assignment.setScannedBy(actor);
        assignment.setStatus("ASSIGNED");
        assignment.setIdempotencyKey(isBlank(req.getIdempotencyKey()) ? null : req.getIdempotencyKey().trim());

        ComponentAssignment saved = assignmentRepository.save(assignment);
        String auditAction = "MANUAL_ENTRY".equals(method) ? "PART_MANUAL_ENTRY" : "PART_SCANNED";
        eventService.recordEvent(order.getId(), order.getOrderNumber(), auditAction, actor,
                "[" + resolvedStationName + "] Consumed " + targetLine.getQrCodeId()
                        + " (" + targetLine.getComponentNumber() + ") via " + method);
        integrationClient.emitAuditEvent(auditAction, prevOrderStatus, order.getStatus(),
                order.getOrderNumber(), null, order.getPanelNumber(),
                "[" + resolvedStationName + "] " + method + " consumed " + targetLine.getQrCodeId()
                        + " (" + targetLine.getComponentNumber() + ")");

        return saved;
    }

    @Transactional
    public ProductionOrder undoLineScan(Long orderId, Long lineId, String actor) {
        ProductionOrder order = orderRepository.findByIdForUpdate(orderId)
                .orElseGet(() -> getOrderById(orderId));
        if (!SCAN_ALLOWED_STATUSES.contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_OPEN",
                    "Cannot undo scan when order status is " + order.getStatus());
        }
        ProductionOrderLine target = order.getLines().stream()
                .filter(l -> l.getId().equals(lineId))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Order line not found: " + lineId));
        if (!target.isAssigned()) {
            return order;
        }
        Long stId = target.getStationId();
        target.setAssigned(false);
        target.setAssignedQty(BigDecimal.ZERO);
        target.setStationId(null);
        target.setStationName(null);
        target.setConsumptionMethod(null);
        target.setScannedBy(null);
        target.setScannedAt(null);

        if (stId != null) {
            for (OrderStationStatus oss : order.getStationStatuses()) {
                if (oss.getStationId().equals(stId) && "STATION_COMPLETED".equals(oss.getStatus())) {
                    oss.setStatus("IN_PROGRESS");
                    oss.setCompletedBy(null);
                    oss.setCompletedAt(null);
                }
            }
        }

        List<ComponentAssignment> activeAssigns = assignmentRepository
                .findByProductionOrderIdAndQrCodeIdAndStatus(orderId, target.getQrCodeId(), "ASSIGNED");
        for (ComponentAssignment a : activeAssigns) {
            a.setStatus("REVERSED");
            assignmentRepository.save(a);
        }
        ProductionOrder saved = orderRepository.save(order);
        eventService.recordEvent(order.getId(), order.getOrderNumber(), "SCAN_UNDONE", actor,
                "Reversed child part " + target.getQrCodeId() + " (" + target.getComponentNumber() + ")");
        return saved;
    }

    @Transactional
    public ProductionOrder completeStation(Long orderId, Long stationId, String actor) {
        ProductionOrder order = getOrderById(orderId);
        if (!SCAN_ALLOWED_STATUSES.contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_OPEN",
                    "Station cannot be completed from status " + order.getStatus());
        }
        List<ProductionOrderLine> stationLines = order.getLines().stream()
                .filter(l -> stationId.equals(l.getAllocatedStationId()))
                .toList();
        if (stationLines.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "No child parts allocated to this station on Request " + order.getOrderNumber());
        }
        List<String> remaining = stationLines.stream()
                .filter(l -> !l.isAssigned())
                .map(ProductionOrderLine::getQrCodeId)
                .toList();
        if (!remaining.isEmpty() && !order.isExceptionApproved()) {
            throw new ApiException(HttpStatus.CONFLICT, "STATION_INCOMPLETE",
                    "Cannot complete station: " + remaining.size() + " child part(s) remaining ("
                            + String.join(", ", remaining.stream().limit(5).toList()) + ")",
                    Map.of("remainingParts", remaining));
        }

        OrderStationStatus targetStatus = order.getStationStatuses().stream()
                .filter(s -> s.getStationId().equals(stationId))
                .findFirst()
                .orElseGet(() -> {
                    OrderStationStatus oss = new OrderStationStatus();
                    oss.setStationId(stationId);
                    oss.setStationName(stationLines.get(0).getAllocatedStationName() != null
                            ? stationLines.get(0).getAllocatedStationName() : "Station " + stationId);
                    order.addStationStatus(oss);
                    return oss;
                });

        String prevSt = targetStatus.getStatus();
        targetStatus.setStatus("STATION_COMPLETED");
        targetStatus.setCompletedBy(actor);
        targetStatus.setCompletedAt(Instant.now());

        ProductionOrder saved = orderRepository.save(order);
        eventService.recordEvent(saved.getId(), saved.getOrderNumber(), "STATION_COMPLETED", actor,
                targetStatus.getStationName() + " completed (" + stationLines.size() + "/" + stationLines.size() + " parts)");
        integrationClient.emitAuditEvent("STATION_COMPLETED", prevSt, "STATION_COMPLETED",
                saved.getOrderNumber(), null, saved.getPanelNumber(),
                targetStatus.getStationName() + " completed by " + actor);
        return saved;
    }

    @Transactional
    public ProductionOrder approveException(Long id, ReasonRequest req, String actor) {
        ProductionOrder order = getOrderById(id);
        order.setExceptionApproved(true);
        order.setExceptionReason(req.getReason().trim());
        order.setExceptionApprovedBy(actor);
        ProductionOrder saved = orderRepository.save(order);
        eventService.recordEvent(saved.getId(), saved.getOrderNumber(), "EXCEPTION_APPROVED", actor,
                "Exception approved: " + req.getReason().trim());
        return saved;
    }

    @Transactional
    public ProductionOrder completeOrder(Long id, String actor) {
        ProductionOrder order = getOrderById(id);
        if (!SCAN_ALLOWED_STATUSES.contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_OPEN",
                    "Order cannot be submitted to Quality from status " + order.getStatus());
        }

        List<String> missingItems = order.getLines().stream()
                .filter(l -> !l.isAssigned())
                .map(l -> l.getQrCodeId() + " (" + l.getComponentNumber() + ")")
                .toList();

        if (!missingItems.isEmpty() && !order.isExceptionApproved()) {
            throw new ApiException(HttpStatus.CONFLICT, "PRODUCTION_INCOMPLETE",
                    "Cannot submit incomplete assembly to Quality: " + missingItems.size() + " child part(s) remaining",
                    Map.of("missingItems", missingItems));
        }

        // Only enforce per-station completion if explicit line allocations exist
        boolean hasAllocatedLines = order.getLines().stream().anyMatch(l -> l.getAllocatedStationId() != null);
        if (hasAllocatedLines && !order.isExceptionApproved()) {
            List<String> uncompletedStations = order.getStationStatuses().stream()
                    .filter(oss -> !"STATION_COMPLETED".equals(oss.getStatus())
                            && order.getLines().stream().anyMatch(l -> oss.getStationId().equals(l.getAllocatedStationId())))
                    .map(OrderStationStatus::getStationName)
                    .toList();

            if (!uncompletedStations.isEmpty()) {
                throw new ApiException(HttpStatus.CONFLICT, "STATION_NOT_COMPLETED",
                        "Complete all stations before Final Submit to Quality: " + String.join(", ", uncompletedStations));
            }
        }

        String prev = order.getStatus();
        order.setStatus("WAITING_FOR_QUALITY");
        order.setCompletedAt(Instant.now());
        order.setCompletedBy(actor);
        ProductionOrder saved = orderRepository.save(order);
        eventService.recordEvent(saved.getId(), saved.getOrderNumber(), "FINAL_SUBMIT_TO_QUALITY", actor,
                "Production completed all stations; submitted to Quality (WAITING_FOR_QUALITY)");
        integrationClient.emitAuditEvent("FINAL_SUBMIT_TO_QUALITY", prev, "WAITING_FOR_QUALITY",
                saved.getOrderNumber(), null, saved.getPanelNumber(),
                "Submitted completed Panel " + saved.getPanelNumber() + " to Quality");
        return saved;
    }

    @Transactional
    public ProductionOrder reopenOrder(Long id, ReasonRequest req, String actor) {
        ProductionOrder order = getOrderById(id);
        if ("RELEASED_TO_FINAL".equals(order.getStatus()) || "CANCELLED".equals(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_OPEN",
                    "Cannot reopen order in status " + order.getStatus());
        }
        String prev = order.getStatus();
        order.setStatus("REWORK");
        ProductionOrder saved = orderRepository.save(order);
        eventService.recordEvent(saved.getId(), saved.getOrderNumber(), "REOPENED_FOR_REWORK", actor,
                req.getReason().trim());
        integrationClient.emitAuditEvent("REOPENED_FOR_REWORK", prev, "REWORK",
                saved.getOrderNumber(), null, saved.getPanelNumber(),
                "Reopened for rework: " + req.getReason().trim());
        return saved;
    }

    @Transactional
    public ProductionOrder updateQaStatus(Long id, String status, String remarks, String actor) {
        String normalized = status != null ? status.trim().toUpperCase() : "";
        if (!QA_SYNC_STATUSES.contains(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Invalid QA sync status: " + status);
        }
        ProductionOrder order = getOrderById(id);
        order.setStatus(normalized);
        ProductionOrder saved = orderRepository.save(order);
        eventService.recordEvent(saved.getId(), saved.getOrderNumber(), "QA_STATUS_UPDATED", actor,
                "Status updated to " + normalized + (remarks != null && !remarks.isBlank() ? ": " + remarks : ""));
        return saved;
    }

    @Transactional(readOnly = true)
    public List<ComponentAssignment> getOrderComponents(Long id) {
        getOrderById(id);
        return assignmentRepository.findByProductionOrderIdOrderByScannedAtAsc(id);
    }

    @Transactional(readOnly = true)
    public List<ProductionEvent> getOrderEvents(Long id) {
        getOrderById(id);
        return eventRepository.findByOrderIdOrderByEventTimeAsc(id);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getProductionSummary() {
        List<ProductionOrder> orders = orderRepository.findAllByOrderByCreatedAtDesc();
        Map<String, Long> byStatus = new LinkedHashMap<>();
        long pendingLines = 0;
        long totalLines = 0;
        Map<String, Long> operatorCompleted = new LinkedHashMap<>();
        long completedWithTiming = 0;
        long totalCycleMinutes = 0;

        for (ProductionOrder o : orders) {
            byStatus.merge(o.getStatus(), 1L, Long::sum);
            for (ProductionOrderLine line : o.getLines()) {
                totalLines++;
                if (!line.isAssigned()) {
                    pendingLines++;
                }
            }
            if (o.getCompletedBy() != null && !o.getCompletedBy().isBlank()) {
                operatorCompleted.merge(o.getCompletedBy(), 1L, Long::sum);
            }
            if (o.getStartedAt() != null && o.getCompletedAt() != null) {
                completedWithTiming++;
                totalCycleMinutes += Math.max(0, Duration.between(o.getStartedAt(), o.getCompletedAt()).toMinutes());
            }
        }

        long waitingForStore = orders.stream()
                .filter(o -> Set.of("WAITING_FOR_STORE", "STORE_PENDING", "MATERIAL_PICKING").contains(o.getStatus()))
                .count();
        long materialReceived = orders.stream()
                .filter(o -> !Set.of("DRAFT", "BOM_UPLOADED", "WAITING_FOR_STORE", "STORE_PENDING", "MATERIAL_PICKING", "CANCELLED").contains(o.getStatus()))
                .count();
        long inProgress = orders.stream()
                .filter(o -> Set.of("ASSEMBLY_IN_PROGRESS", "IN_PRODUCTION", "IN_PROGRESS", "REWORK").contains(o.getStatus()))
                .count();
        long pendingAssembly = orders.stream()
                .filter(o -> Set.of("MATERIAL_ISSUED", "IN_PRODUCTION", "RELEASED").contains(o.getStatus()))
                .count();
        long submittedToQuality = orders.stream()
                .filter(o -> Set.of("WAITING_FOR_QUALITY", "INSPECTION_IN_PROGRESS", "QA_PENDING").contains(o.getStatus()))
                .count();
        long approvedProducts = orders.stream()
                .filter(o -> Set.of("APPROVED", "QA_PASS", "RELEASED_TO_FINAL").contains(o.getStatus()))
                .count();
        long openCount = waitingForStore + materialReceived - approvedProducts;

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalOrders", orders.size());
        summary.put("totalRequests", orders.size());
        summary.put("waitingForStore", waitingForStore);
        summary.put("storePendingOrders", waitingForStore);
        summary.put("materialReceived", materialReceived);
        summary.put("inProgress", inProgress);
        summary.put("inProductionOrders", inProgress);
        summary.put("pendingAssembly", pendingAssembly);
        summary.put("submittedToQuality", submittedToQuality);
        summary.put("qaPendingOrders", submittedToQuality);
        summary.put("approvedProducts", approvedProducts);
        summary.put("openOrders", Math.max(0, openCount));
        summary.put("completedOrders", submittedToQuality + approvedProducts);
        summary.put("pendingBomLines", pendingLines);
        summary.put("totalBomLines", totalLines);
        summary.put("statusCounts", byStatus);
        summary.put("operatorWiseCompleted", operatorCompleted);
        summary.put("avgCycleTimeMinutes", completedWithTiming > 0 ? (totalCycleMinutes / completedWithTiming) : 0);
        return summary;
    }

    private Station resolveTargetStation(Long stationId, Map<Long, Station> stationById) {
        if (stationId == null || !stationById.containsKey(stationId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Station ID is invalid or inactive: " + stationId);
        }
        return stationById.get(stationId);
    }

    private void syncStationStatuses(ProductionOrder order, Map<Long, String> operatorOverrides) {
        Map<Long, String> existingOperators = new LinkedHashMap<>();
        Map<Long, OrderStationStatus> existingByStation = new LinkedHashMap<>();
        for (OrderStationStatus oss : order.getStationStatuses()) {
            existingByStation.put(oss.getStationId(), oss);
            if (oss.getAssignedOperator() != null) {
                existingOperators.put(oss.getStationId(), oss.getAssignedOperator());
            }
        }
        if (operatorOverrides != null) {
            operatorOverrides.forEach((k, v) -> {
                if (v != null && !v.isBlank()) existingOperators.put(k, v.trim());
            });
        }

        Map<Long, String> activeAllocatedStations = new LinkedHashMap<>();
        for (ProductionOrderLine line : order.getLines()) {
            if (line.getAllocatedStationId() != null) {
                activeAllocatedStations.put(line.getAllocatedStationId(), line.getAllocatedStationName());
            }
        }

        order.getStationStatuses().removeIf(oss -> !activeAllocatedStations.containsKey(oss.getStationId()));
        for (var entry : activeAllocatedStations.entrySet()) {
            Long stId = entry.getKey();
            String stName = entry.getValue();
            OrderStationStatus oss = existingByStation.get(stId);
            if (oss == null) {
                oss = new OrderStationStatus();
                oss.setStationId(stId);
                oss.setStationName(stName);
                oss.setStatus("PENDING");
                order.addStationStatus(oss);
            } else {
                oss.setStationName(stName);
            }
            if (existingOperators.containsKey(stId)) {
                oss.setAssignedOperator(existingOperators.get(stId));
            }
            long totalSt = order.getLines().stream().filter(l -> stId.equals(l.getAllocatedStationId())).count();
            long doneSt = order.getLines().stream().filter(l -> stId.equals(l.getAllocatedStationId()) && l.isAssigned()).count();
            if (doneSt == 0 && "STATION_COMPLETED".equals(oss.getStatus())) {
                oss.setStatus("PENDING");
            } else if (doneSt > 0 && doneSt < totalSt && !"IN_PROGRESS".equals(oss.getStatus())) {
                oss.setStatus("IN_PROGRESS");
                oss.setCompletedBy(null);
                oss.setCompletedAt(null);
            }
        }
    }

    private void applyProductStationTemplates(ProductionOrder order) {
        try {
            String key = !isBlank(order.getProductNumber()) ? order.getProductNumber() : order.getPanelNumber();
            List<Map<String, Object>> rules = integrationClient.getStationComponentRules(key);
            if ((rules == null || rules.isEmpty()) && !isBlank(order.getPanelNumber())
                    && !order.getPanelNumber().equalsIgnoreCase(key)) {
                rules = integrationClient.getStationComponentRules(order.getPanelNumber());
            }
            if (rules == null || rules.isEmpty()) {
                return;
            }
            Map<String, BigDecimal> remainingQuotaByRule = new LinkedHashMap<>();
            for (Map<String, Object> r : rules) {
                Long stId = r.get("stationId") != null ? Long.valueOf(String.valueOf(r.get("stationId"))) : null;
                String stName = r.get("stationName") != null ? String.valueOf(r.get("stationName")) : null;
                String compNo = r.get("componentNumber") != null ? String.valueOf(r.get("componentNumber")) : null;
                BigDecimal qty = r.get("requiredQuantity") != null
                        ? new BigDecimal(String.valueOf(r.get("requiredQuantity"))) : BigDecimal.ONE;
                if (stId == null || compNo == null) continue;
                String ruleKey = stId + "|" + compNo.toUpperCase();
                remainingQuotaByRule.merge(ruleKey, qty, BigDecimal::add);
                for (ProductionOrderLine line : order.getLines()) {
                    if (line.getAllocatedStationId() == null
                            && line.getComponentNumber().equalsIgnoreCase(compNo)) {
                        BigDecimal rem = remainingQuotaByRule.getOrDefault(ruleKey, BigDecimal.ZERO);
                        if (rem.compareTo(BigDecimal.ZERO) > 0) {
                            line.setAllocatedStationId(stId);
                            line.setAllocatedStationName(stName != null ? stName : "Station " + stId);
                            remainingQuotaByRule.put(ruleKey, rem.subtract(line.getRequiredQty()));
                        }
                    }
                }
            }
            syncStationStatuses(order, null);
        } catch (Exception ignored) {
            // Safe fallback if no station templates configured
        }
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
