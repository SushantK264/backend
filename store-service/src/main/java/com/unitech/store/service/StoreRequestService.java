package com.unitech.store.service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.unitech.store.client.StoreIntegrationClient;
import com.unitech.store.client.StoreIntegrationClient.OrderLineInfo;
import com.unitech.store.client.StoreIntegrationClient.ProductionOrderInfo;
import com.unitech.store.entity.StoreMaterialRequest;
import com.unitech.store.entity.StoreMaterialRequestItem;
import com.unitech.store.exception.ApiException;
import com.unitech.store.repository.StoreMaterialRequestRepository;

@Service
public class StoreRequestService {

    private static final Set<String> PENDING_STATUSES = Set.of("PENDING", "WAITING_FOR_STORE", "MATERIAL_PICKING");
    private static final Set<String> COMPLETED_STATUSES = Set.of("COMPLETED", "MATERIAL_ISSUED");

    private final StoreMaterialRequestRepository requestRepository;
    private final StoreIntegrationClient integrationClient;

    public StoreRequestService(
            StoreMaterialRequestRepository requestRepository,
            StoreIntegrationClient integrationClient) {
        this.requestRepository = requestRepository;
        this.integrationClient = integrationClient;
    }

    @Transactional
    public StoreMaterialRequest createRequest(Long productionOrderId, String remarks, String actor) {
        if (productionOrderId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "productionOrderId is required");
        }
        var existing = requestRepository.findByProductionOrderId(productionOrderId);
        if (existing.isPresent()) {
            return existing.get();
        }
        var activeHead = findActiveQueueHead();
        if (activeHead.isPresent()) {
            StoreMaterialRequest active = activeHead.get();
            throw new ApiException(HttpStatus.CONFLICT, "STORE_BUSY",
                    "Store already has active Request " + active.getRequestNumber()
                            + " (Panel " + active.getPanelNumber()
                            + "). Wait until Store completes and returns it before sending another request.");
        }

        ProductionOrderInfo order = integrationClient.getProductionOrder(productionOrderId);
        if (order.lines() == null || order.lines().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Production order has no BOM material lines: " + order.orderNumber());
        }

        String requestNo = (order.orderNumber() != null && order.orderNumber().startsWith("REQ-"))
                ? order.orderNumber()
                : "REQ-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        StoreMaterialRequest req = new StoreMaterialRequest();
        req.setRequestNumber(requestNo);
        req.setProductionOrderId(order.id());
        req.setOrderNumber(order.orderNumber());
        req.setPanelNumber(order.panelNumber());
        req.setPlantNumber(order.plantNumber() != null ? order.plantNumber() : "1000");
        req.setBomId(order.bomId());
        req.setBomNumber(order.bomNumber());
        req.setBomRevision(order.bomRevision());
        req.setStatus("WAITING_FOR_STORE");
        req.setRequestedBy(actor);
        req.setRemarks(remarks);

        for (OrderLineInfo line : order.lines()) {
            StoreMaterialRequestItem item = new StoreMaterialRequestItem();
            item.setBomItemId(line.bomItemId());
            item.setItemNumber(line.itemNumber());
            item.setComponentNumber(line.componentNumber());
            item.setDescription(line.description());
            item.setQuantity(line.requiredQty());
            item.setUnit(line.unit());
            item.setQrCodeId(line.qrCodeId() != null ? line.qrCodeId() : "");
            item.setBatchQr(line.batchQr());
            item.setChecked(false);
            item.setQrVerified(false);
            req.addItem(item);
        }

        StoreMaterialRequest saved = requestRepository.save(req);
        integrationClient.emitAuditEvent("REQUEST_SENT_TO_STORE", "BOM_UPLOADED", "WAITING_FOR_STORE",
                saved.getRequestNumber(), saved.getPanelNumber(),
                "Material Request " + saved.getRequestNumber() + " (" + saved.getItems().size() + " child parts) sent to Store");
        return saved;
    }

    @Transactional(readOnly = true)
    public List<StoreMaterialRequest> getRequests(String status) {
        if (status != null && "PENDING".equalsIgnoreCase(status.trim())) {
            // Store processes strictly one active request at a time in FIFO order.
            return findActiveQueueHead().map(List::of).orElseGet(List::of);
        }
        List<StoreMaterialRequest> all = requestRepository.findAllByOrderByRequestedAtDesc();
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status.trim())) {
            return all;
        }
        String norm = status.trim().toUpperCase();
        if ("COMPLETED".equals(norm)) {
            return all.stream().filter(r -> COMPLETED_STATUSES.contains(r.getStatus())).toList();
        }
        return all.stream().filter(r -> norm.equalsIgnoreCase(r.getStatus())).toList();
    }

    @Transactional(readOnly = true)
    public StoreMaterialRequest getRequestById(Long id) {
        return requestRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Store request not found: " + id));
    }

    @Transactional
    public StoreMaterialRequest toggleItemCheck(Long requestId, Long itemId, boolean checked, String actor) {
        StoreMaterialRequest req = getRequestById(requestId);
        if (COMPLETED_STATUSES.contains(req.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "REQUEST_ALREADY_COMPLETED",
                    "Completed store request cannot be modified");
        }
        assertActiveQueueTurn(req);
        StoreMaterialRequestItem target = req.getItems().stream()
                .filter(i -> i.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Request item not found: " + itemId));

        target.setChecked(checked);
        target.setCheckedBy(checked ? actor : null);
        target.setCheckedAt(checked ? Instant.now() : null);
        if (!checked) {
            target.setQrVerified(false);
            target.setQrVerifiedBy(null);
            target.setQrVerifiedAt(null);
        }

        long anyChecked = req.getItems().stream().filter(StoreMaterialRequestItem::isChecked).count();
        String prev = req.getStatus();
        String next = anyChecked > 0 ? "MATERIAL_PICKING" : "WAITING_FOR_STORE";
        req.setStatus(next);

        StoreMaterialRequest saved = requestRepository.save(req);
        if (!prev.equals(next)) {
            integrationClient.emitAuditEvent("STORE_PICKING_STATUS", prev, next,
                    saved.getRequestNumber(), saved.getPanelNumber(),
                    "Store picking updated: " + anyChecked + "/" + saved.getItems().size() + " parts checked");
        }
        return saved;
    }

    @Transactional
    public StoreMaterialRequest verifyQrItem(Long requestId, String qrCodeId, String actor) {
        StoreMaterialRequest req = getRequestById(requestId);
        if (COMPLETED_STATUSES.contains(req.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "REQUEST_ALREADY_COMPLETED",
                    "Completed store request cannot be modified");
        }
        assertActiveQueueTurn(req);
        if (qrCodeId == null || qrCodeId.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "QR code is required");
        }
        String scanned = qrCodeId.trim();
        StoreMaterialRequestItem target = req.getItems().stream()
                .filter(i -> i.getQrCodeId().equalsIgnoreCase(scanned))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "QR_WRONG_REQUEST",
                        "QR '" + scanned + "' does not belong to Request " + req.getRequestNumber() + "."));

        Instant now = Instant.now();
        target.setQrVerified(true);
        target.setQrVerifiedBy(actor);
        target.setQrVerifiedAt(now);
        target.setChecked(true);
        target.setCheckedBy(actor);
        target.setCheckedAt(now);

        String prev = req.getStatus();
        req.setStatus("MATERIAL_PICKING");
        StoreMaterialRequest saved = requestRepository.save(req);
        integrationClient.emitAuditEvent("STORE_QR_VERIFIED", prev, saved.getStatus(),
                saved.getRequestNumber(), saved.getPanelNumber(),
                "Verified child part QR " + target.getQrCodeId() + " (" + target.getComponentNumber() + ")");
        return saved;
    }

    @Transactional
    public StoreMaterialRequest checkAllItems(Long requestId, boolean checked, String actor) {
        StoreMaterialRequest req = getRequestById(requestId);
        if (COMPLETED_STATUSES.contains(req.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "REQUEST_ALREADY_COMPLETED",
                    "Completed store request cannot be modified");
        }
        assertActiveQueueTurn(req);
        Instant now = Instant.now();
        for (StoreMaterialRequestItem item : req.getItems()) {
            item.setChecked(checked);
            item.setCheckedBy(checked ? actor : null);
            item.setCheckedAt(checked ? now : null);
            if (!checked) {
                item.setQrVerified(false);
                item.setQrVerifiedBy(null);
                item.setQrVerifiedAt(null);
            }
        }
        req.setStatus(checked ? "MATERIAL_PICKING" : "WAITING_FOR_STORE");
        return requestRepository.save(req);
    }

    @Transactional
    public StoreMaterialRequest completeRequest(Long requestId, String actor) {
        StoreMaterialRequest req = getRequestById(requestId);
        if (COMPLETED_STATUSES.contains(req.getStatus())) {
            return req;
        }
        assertActiveQueueTurn(req);
        List<String> unchecked = req.getItems().stream()
                .filter(i -> !i.isChecked())
                .map(i -> i.getQrCodeId() + " (" + i.getComponentNumber() + ")")
                .toList();

        if (!unchecked.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "CHECKLIST_INCOMPLETE",
                    "All required components must be confirmed before issuing to Production: " + unchecked.size() + " pending",
                    Map.of("uncheckedItems", unchecked));
        }

        String prev = req.getStatus();
        req.setStatus("MATERIAL_ISSUED");
        req.setCompletedBy(actor);
        req.setCompletedAt(Instant.now());
        StoreMaterialRequest saved = requestRepository.save(req);

        integrationClient.notifyProductionStoreComplete(saved.getProductionOrderId(), saved.getRequestNumber());
        integrationClient.emitAuditEvent("MATERIAL_ISSUED", prev, "MATERIAL_ISSUED",
                saved.getRequestNumber(), saved.getPanelNumber(),
                "Issued all " + saved.getItems().size() + " child parts to Production");
        return saved;
    }

    @Transactional(readOnly = true)
    public StoreMaterialRequest getRequestByOrderId(Long productionOrderId) {
        return requestRepository.findByProductionOrderId(productionOrderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Store request not found for order: " + productionOrderId));
    }

    @Transactional
    public StoreMaterialRequest updateRemarks(Long requestId, String remarks, String actor) {
        StoreMaterialRequest req = getRequestById(requestId);
        if (COMPLETED_STATUSES.contains(req.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "REQUEST_ALREADY_COMPLETED",
                    "Completed store request remarks cannot be edited");
        }
        assertActiveQueueTurn(req);
        req.setRemarks(remarks != null ? remarks.trim() : null);
        return requestRepository.save(req);
    }

    @Transactional
    public StoreMaterialRequest updateRequestFromProduction(
            Long productionOrderId,
            String panelNumber,
            String bomRevision,
            String remarks) {
        StoreMaterialRequest req = getRequestByOrderId(productionOrderId);
        assertMutableFromProduction(req, "edit");
        if (panelNumber != null && !panelNumber.isBlank()) {
            req.setPanelNumber(panelNumber.trim());
        }
        if (bomRevision != null && !bomRevision.isBlank()) {
            req.setBomRevision(bomRevision.trim());
        }
        if (remarks != null) {
            req.setRemarks(remarks.trim());
        }
        return requestRepository.save(req);
    }

    @Transactional
    public void deleteRequestFromProduction(Long productionOrderId) {
        var existing = requestRepository.findByProductionOrderId(productionOrderId);
        if (existing.isEmpty()) {
            return;
        }
        StoreMaterialRequest req = existing.get();
        assertMutableFromProduction(req, "delete");
        requestRepository.delete(req);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getStoreDashboardSummary() {
        List<StoreMaterialRequest> all = requestRepository.findAllByOrderByRequestedAtDesc();
        long newRequests = all.stream()
                .filter(r -> PENDING_STATUSES.contains(r.getStatus())
                        && r.getItems().stream().noneMatch(StoreMaterialRequestItem::isChecked))
                .count();
        long pendingPicking = all.stream().filter(r -> PENDING_STATUSES.contains(r.getStatus())).count();
        long inProgress = all.stream()
                .filter(r -> PENDING_STATUSES.contains(r.getStatus())
                        && r.getItems().stream().anyMatch(StoreMaterialRequestItem::isChecked))
                .count();
        long completed = all.stream().filter(r -> COMPLETED_STATUSES.contains(r.getStatus())).count();
        long issuedPartsCount = all.stream()
                .filter(r -> COMPLETED_STATUSES.contains(r.getStatus()))
                .mapToLong(r -> r.getItems().size())
                .sum();

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("totalRequests", all.size());
        map.put("newRequests", newRequests);
        map.put("pendingMaterialPicking", pendingPicking);
        map.put("inProgress", inProgress);
        map.put("completedRequests", completed);
        map.put("materialIssued", completed);
        map.put("totalIssuedParts", issuedPartsCount);
        return map;
    }

    private java.util.Optional<StoreMaterialRequest> findActiveQueueHead() {
        return requestRepository.findAllByOrderByRequestedAtAscIdAsc().stream()
                .filter(r -> PENDING_STATUSES.contains(r.getStatus()))
                .findFirst();
    }

    private void assertActiveQueueTurn(StoreMaterialRequest req) {
        var head = findActiveQueueHead();
        if (head.isPresent() && !head.get().getId().equals(req.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "STORE_QUEUE_BUSY",
                    "Complete active Store Request " + head.get().getRequestNumber()
                            + " first before processing " + req.getRequestNumber());
        }
    }

    private void assertMutableFromProduction(StoreMaterialRequest req, String action) {
        if (COMPLETED_STATUSES.contains(req.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "REQUEST_ALREADY_COMPLETED",
                    "Cannot " + action + " request " + req.getRequestNumber()
                            + ": Store handover is already completed.");
        }
        long checkedCount = req.getItems().stream()
                .filter(StoreMaterialRequestItem::isChecked)
                .count();
        if (checkedCount > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "STORE_IN_PROGRESS",
                    "Cannot " + action + " request " + req.getRequestNumber()
                            + ": Store picking is already in progress ("
                            + checkedCount + " of " + req.getItems().size() + " materials checked).");
        }
    }
}
