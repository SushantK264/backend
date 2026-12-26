package com.unitech.store.service;

import java.math.BigDecimal;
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
import com.unitech.store.client.StoreIntegrationClient.ComponentInfo;
import com.unitech.store.client.StoreIntegrationClient.OrderLineInfo;
import com.unitech.store.client.StoreIntegrationClient.ProductionOrderInfo;
import com.unitech.store.dto.IssueReversalRequest;
import com.unitech.store.dto.MaterialIssueRequest;
import com.unitech.store.dto.MaterialReceiptRequest;
import com.unitech.store.dto.StockAdjustmentRequest;
import com.unitech.store.dto.StockBalanceResponse;
import com.unitech.store.entity.MaterialIssue;
import com.unitech.store.entity.StockBalance;
import com.unitech.store.entity.StockTransaction;
import com.unitech.store.exception.ApiException;
import com.unitech.store.repository.MaterialIssueRepository;
import com.unitech.store.repository.StockBalanceRepository;
import com.unitech.store.repository.StockTransactionRepository;

@Service
public class StoreService {

    private static final Set<String> ISSUE_ALLOWED_ORDER_STATUSES = Set.of("RELEASED", "IN_PROGRESS", "REWORK");

    private final StockBalanceRepository stockBalanceRepository;
    private final StockTransactionRepository stockTransactionRepository;
    private final MaterialIssueRepository materialIssueRepository;
    private final StoreIntegrationClient integrationClient;

    public StoreService(
            StockBalanceRepository stockBalanceRepository,
            StockTransactionRepository stockTransactionRepository,
            MaterialIssueRepository materialIssueRepository,
            StoreIntegrationClient integrationClient) {
        this.stockBalanceRepository = stockBalanceRepository;
        this.stockTransactionRepository = stockTransactionRepository;
        this.materialIssueRepository = materialIssueRepository;
        this.integrationClient = integrationClient;
    }

    @Transactional
    public StockTransaction receiveMaterial(MaterialReceiptRequest req, String actor) {
        if (req.getIdempotencyKey() != null && !req.getIdempotencyKey().isBlank()) {
            var existing = stockTransactionRepository.findByIdempotencyKey(req.getIdempotencyKey().trim());
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        ComponentInfo comp = integrationClient.getActiveComponent(req.getComponentNumber().trim());
        integrationClient.validateActiveSupplier(req.getSupplierCode());

        if (comp.unit() != null && !comp.unit().isBlank() && !comp.unit().equalsIgnoreCase(req.getUnit().trim())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Unit mismatch for component " + comp.componentNumber()
                            + ": expected " + comp.unit() + ", got " + req.getUnit());
        }

        String plant = normalizePlant(req.getPlantNumber());
        String batch = normalizeBatch(req.getBatchNumber());

        StockBalance balance = stockBalanceRepository
                .findForUpdate(comp.componentNumber(), plant, batch)
                .orElseGet(() -> {
                    StockBalance b = new StockBalance();
                    b.setComponentNumber(comp.componentNumber());
                    b.setComponentDescription(comp.description());
                    b.setPlantNumber(plant);
                    b.setBatchNumber(batch);
                    b.setUnit(req.getUnit().trim());
                    return b;
                });

        if (balance.getUnit() != null && !balance.getUnit().equalsIgnoreCase(req.getUnit().trim())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Unit mismatch with existing stock balance: " + balance.getUnit());
        }

        balance.setComponentDescription(comp.description());
        if (req.getStorageLocation() != null && !req.getStorageLocation().isBlank()) {
            balance.setStorageLocation(req.getStorageLocation().trim());
        }
        if (req.getMinStockQty() != null && req.getMinStockQty().compareTo(BigDecimal.ZERO) >= 0) {
            balance.setMinStockQty(req.getMinStockQty());
        }
        balance.setOnHandQty(balance.getOnHandQty().add(req.getQuantity()));
        stockBalanceRepository.save(balance);

        StockTransaction txn = new StockTransaction();
        txn.setTransactionNumber("TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        txn.setTransactionType("RECEIPT");
        txn.setComponentNumber(comp.componentNumber());
        txn.setPlantNumber(plant);
        txn.setBatchNumber(batch);
        txn.setQuantity(req.getQuantity());
        txn.setUnit(req.getUnit().trim());
        txn.setReferenceType(isBlank(req.getReferenceType()) ? "GRN" : req.getReferenceType().trim());
        txn.setReferenceId(req.getReferenceId());
        txn.setSupplierCode(req.getSupplierCode());
        txn.setUserId(actor);
        txn.setReason(isBlank(req.getReason()) ? "Material receipt" : req.getReason().trim());
        txn.setIdempotencyKey(isBlank(req.getIdempotencyKey()) ? null : req.getIdempotencyKey().trim());

        return stockTransactionRepository.save(txn);
    }

    @Transactional(readOnly = true)
    public List<StockBalanceResponse> queryStock(
            String componentNumber, String plant, String batch, boolean lowStockOnly) {
        return stockBalanceRepository.findAllByOrderByComponentNumberAscPlantNumberAsc().stream()
                .filter(b -> isBlank(componentNumber) || b.getComponentNumber().equalsIgnoreCase(componentNumber.trim()))
                .filter(b -> isBlank(plant) || b.getPlantNumber().equalsIgnoreCase(plant.trim()))
                .filter(b -> isBlank(batch) || b.getBatchNumber().equalsIgnoreCase(batch.trim()))
                .map(b -> new StockBalanceResponse(
                        b.getId(),
                        b.getComponentNumber(),
                        b.getComponentDescription(),
                        b.getPlantNumber(),
                        b.getStorageLocation(),
                        b.getBatchNumber(),
                        b.getUnit(),
                        b.getOnHandQty(),
                        b.getReservedQty(),
                        b.getAvailableQty(),
                        b.getMinStockQty(),
                        b.getMinStockQty().compareTo(BigDecimal.ZERO) > 0
                                && b.getAvailableQty().compareTo(b.getMinStockQty()) <= 0,
                        b.getUpdatedAt()))
                .filter(r -> !lowStockOnly || r.lowStock())
                .toList();
    }

    @Transactional(readOnly = true)
    public List<StockTransaction> getTransactions(String type, String componentNumber, String referenceId) {
        return stockTransactionRepository.findAllByOrderByOccurredAtDesc().stream()
                .filter(t -> isBlank(type) || t.getTransactionType().equalsIgnoreCase(type.trim()))
                .filter(t -> isBlank(componentNumber) || t.getComponentNumber().equalsIgnoreCase(componentNumber.trim()))
                .filter(t -> isBlank(referenceId) || referenceId.trim().equalsIgnoreCase(t.getReferenceId()))
                .toList();
    }

    @Transactional
    public MaterialIssue issueToProduction(MaterialIssueRequest req, String actor) {
        if (req.getIdempotencyKey() != null && !req.getIdempotencyKey().isBlank()) {
            var existing = materialIssueRepository.findByIdempotencyKey(req.getIdempotencyKey().trim());
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        ProductionOrderInfo order = integrationClient.getProductionOrder(req.getProductionOrderId());
        if (!ISSUE_ALLOWED_ORDER_STATUSES.contains(order.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_OPEN",
                    "Cannot issue material to order " + order.orderNumber() + " with status " + order.status());
        }

        String compNum = req.getComponentNumber().trim();
        List<OrderLineInfo> matchingLines = order.lines() == null ? List.of()
                : order.lines().stream()
                        .filter(l -> l.componentNumber().equalsIgnoreCase(compNum))
                        .toList();
        if (matchingLines.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Component " + compNum + " is not required by production order " + order.orderNumber());
        }

        String expectedUnit = matchingLines.get(0).unit();
        if (expectedUnit != null && !expectedUnit.equalsIgnoreCase(req.getUnit().trim())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Unit mismatch for component " + compNum + ": order BOM expects " + expectedUnit);
        }

        String plant = !isBlank(req.getPlantNumber()) ? normalizePlant(req.getPlantNumber())
                : normalizePlant(order.plantNumber());
        String batch = normalizeBatch(req.getBatchNumber());

        StockBalance balance = stockBalanceRepository
                .findForUpdate(compNum, plant, batch)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                        "No stock balance found for component " + compNum + " at plant " + plant
                                + (batch.isEmpty() ? "" : " batch " + batch)));

        if (balance.getAvailableQty().compareTo(req.getQuantity()) < 0) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                    "Insufficient stock for " + compNum + ": available " + balance.getAvailableQty()
                            + ", requested " + req.getQuantity());
        }

        balance.setOnHandQty(balance.getOnHandQty().subtract(req.getQuantity()));
        stockBalanceRepository.save(balance);

        MaterialIssue issue = new MaterialIssue();
        issue.setIssueNumber("ISS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        issue.setProductionOrderId(order.id());
        issue.setProductionOrderNumber(order.orderNumber());
        issue.setComponentNumber(compNum);
        issue.setPlantNumber(plant);
        issue.setBatchNumber(batch);
        issue.setUnit(req.getUnit().trim());
        issue.setIssuedQty(req.getQuantity());
        issue.setReturnedQty(BigDecimal.ZERO);
        issue.setStatus("ISSUED");
        issue.setIssuedBy(actor);
        issue.setRemarks(req.getRemarks());
        issue.setIdempotencyKey(isBlank(req.getIdempotencyKey()) ? null : req.getIdempotencyKey().trim());
        MaterialIssue savedIssue = materialIssueRepository.save(issue);

        StockTransaction txn = new StockTransaction();
        txn.setTransactionNumber("TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        txn.setTransactionType("ISSUE");
        txn.setComponentNumber(compNum);
        txn.setPlantNumber(plant);
        txn.setBatchNumber(batch);
        txn.setQuantity(req.getQuantity());
        txn.setUnit(req.getUnit().trim());
        txn.setReferenceType("PRODUCTION_ORDER");
        txn.setReferenceId(order.orderNumber());
        txn.setUserId(actor);
        txn.setReason(isBlank(req.getRemarks()) ? "Issued to order " + order.orderNumber() : req.getRemarks().trim());
        stockTransactionRepository.save(txn);

        return savedIssue;
    }

    @Transactional
    public MaterialIssue reverseIssue(Long issueId, IssueReversalRequest req, String actor) {
        MaterialIssue issue = materialIssueRepository.findById(issueId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Material issue not found: " + issueId));

        BigDecimal remaining = issue.getNetIssuedQty();
        if (remaining.compareTo(BigDecimal.ZERO) <= 0 || "REVERSED".equals(issue.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Material issue is already fully reversed");
        }

        BigDecimal reverseQty = req.getQuantity() != null ? req.getQuantity() : remaining;
        if (reverseQty.compareTo(remaining) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Cannot reverse " + reverseQty + "; remaining issued quantity is " + remaining);
        }

        // Prevent reversing material already consumed by production assignments on that order
        List<MaterialIssue> allIssues = materialIssueRepository
                .findByProductionOrderIdAndComponentNumber(issue.getProductionOrderId(), issue.getComponentNumber());
        BigDecimal totalNetIssued = allIssues.stream()
                .map(MaterialIssue::getNetIssuedQty)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal consumedQty = integrationClient.getConsumedQtyForOrderComponent(
                issue.getProductionOrderId(), issue.getComponentNumber());
        if (totalNetIssued.subtract(reverseQty).compareTo(consumedQty) < 0) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                    "Cannot reverse " + reverseQty + ": " + consumedQty + " already assigned on order "
                            + issue.getProductionOrderNumber());
        }

        StockBalance balance = stockBalanceRepository
                .findForUpdate(issue.getComponentNumber(), issue.getPlantNumber(), issue.getBatchNumber())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Stock balance record missing for reversal"));

        balance.setOnHandQty(balance.getOnHandQty().add(reverseQty));
        stockBalanceRepository.save(balance);

        issue.setReturnedQty(issue.getReturnedQty().add(reverseQty));
        issue.setStatus(issue.getNetIssuedQty().compareTo(BigDecimal.ZERO) == 0 ? "REVERSED" : "PARTIALLY_REVERSED");
        issue.setReversedBy(actor);
        issue.setReversedAt(Instant.now());
        issue.setReversalReason(req.getReason().trim());
        MaterialIssue saved = materialIssueRepository.save(issue);

        StockTransaction txn = new StockTransaction();
        txn.setTransactionNumber("TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        txn.setTransactionType("RETURN");
        txn.setComponentNumber(issue.getComponentNumber());
        txn.setPlantNumber(issue.getPlantNumber());
        txn.setBatchNumber(issue.getBatchNumber());
        txn.setQuantity(reverseQty);
        txn.setUnit(issue.getUnit());
        txn.setReferenceType("ISSUE_REVERSAL");
        txn.setReferenceId(issue.getIssueNumber());
        txn.setUserId(actor);
        txn.setReason(req.getReason().trim());
        stockTransactionRepository.save(txn);

        return saved;
    }

    @Transactional
    public StockTransaction adjustStock(StockAdjustmentRequest req, String actor) {
        if (req.getDeltaQuantity().compareTo(BigDecimal.ZERO) == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Adjustment delta cannot be zero");
        }
        ComponentInfo comp = integrationClient.getActiveComponent(req.getComponentNumber().trim());
        String plant = normalizePlant(req.getPlantNumber());
        String batch = normalizeBatch(req.getBatchNumber());

        StockBalance balance = stockBalanceRepository
                .findForUpdate(comp.componentNumber(), plant, batch)
                .orElseGet(() -> {
                    StockBalance b = new StockBalance();
                    b.setComponentNumber(comp.componentNumber());
                    b.setComponentDescription(comp.description());
                    b.setPlantNumber(plant);
                    b.setBatchNumber(batch);
                    b.setUnit(req.getUnit().trim());
                    return b;
                });

        BigDecimal newOnHand = balance.getOnHandQty().add(req.getDeltaQuantity());
        if (newOnHand.compareTo(balance.getReservedQty()) < 0 || newOnHand.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                    "Adjustment would result in negative available/on-hand stock (" + newOnHand + ")");
        }

        balance.setOnHandQty(newOnHand);
        stockBalanceRepository.save(balance);

        StockTransaction txn = new StockTransaction();
        txn.setTransactionNumber("TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        txn.setTransactionType("ADJUSTMENT");
        txn.setComponentNumber(comp.componentNumber());
        txn.setPlantNumber(plant);
        txn.setBatchNumber(batch);
        txn.setQuantity(req.getDeltaQuantity());
        txn.setUnit(req.getUnit().trim());
        txn.setReferenceType("ADJUSTMENT");
        txn.setReferenceId("ADJ-" + comp.componentNumber());
        txn.setUserId(actor);
        txn.setReason(req.getReason().trim());
        return stockTransactionRepository.save(txn);
    }

    @Transactional(readOnly = true)
    public List<MaterialIssue> getAllIssues(Long orderId, String componentNumber) {
        return materialIssueRepository.findAllByOrderByIssuedAtDesc().stream()
                .filter(i -> orderId == null || orderId.equals(i.getProductionOrderId()))
                .filter(i -> isBlank(componentNumber) || i.getComponentNumber().equalsIgnoreCase(componentNumber.trim()))
                .toList();
    }

    @Transactional(readOnly = true)
    public MaterialIssue getIssueById(Long id) {
        return materialIssueRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Material issue not found: " + id));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getOrderIssueSummary(Long orderId) {
        List<MaterialIssue> issues = materialIssueRepository.findByProductionOrderIdOrderByIssuedAtDesc(orderId);
        Map<String, BigDecimal> netByComponent = new LinkedHashMap<>();
        Map<String, String> latestIssueRefByComponent = new LinkedHashMap<>();
        for (MaterialIssue issue : issues) {
            netByComponent.merge(issue.getComponentNumber(), issue.getNetIssuedQty(), BigDecimal::add);
            latestIssueRefByComponent.putIfAbsent(issue.getComponentNumber(), issue.getIssueNumber());
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("productionOrderId", orderId);
        result.put("issues", issues);
        result.put("netIssuedByComponent", netByComponent);
        result.put("latestIssueRefByComponent", latestIssueRefByComponent);
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getStoreSummary() {
        List<StockBalanceResponse> balances = queryStock(null, null, null, false);
        List<StockBalanceResponse> lowStockAlerts = balances.stream().filter(StockBalanceResponse::lowStock).toList();
        List<StockTransaction> txns = stockTransactionRepository.findAllByOrderByOccurredAtDesc();
        List<MaterialIssue> issues = materialIssueRepository.findAllByOrderByIssuedAtDesc();

        BigDecimal totalOnHand = balances.stream()
                .map(StockBalanceResponse::onHandQty)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long receiptCount = txns.stream().filter(t -> "RECEIPT".equals(t.getTransactionType())).count();
        long issueCount = issues.stream().filter(i -> !"REVERSED".equals(i.getStatus())).count();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("stockLineCount", balances.size());
        summary.put("totalOnHandQty", totalOnHand);
        summary.put("lowStockCount", lowStockAlerts.size());
        summary.put("lowStockAlerts", lowStockAlerts);
        summary.put("receiptCount", receiptCount);
        summary.put("issueCount", issueCount);
        summary.put("transactionCount", txns.size());
        return summary;
    }

    private String normalizePlant(String plant) {
        return isBlank(plant) ? "DEFAULT" : plant.trim();
    }

    private String normalizeBatch(String batch) {
        return isBlank(batch) ? "" : batch.trim();
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
