package com.unitech.masterdata.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.unitech.masterdata.client.MasterIntegrationClient;
import com.unitech.masterdata.dto.BomItemResponse;
import com.unitech.masterdata.dto.BomPreviewResponse;
import com.unitech.masterdata.dto.BomPreviewResponse.PreviewRow;
import com.unitech.masterdata.dto.BomPreviewResponse.RowError;
import com.unitech.masterdata.dto.BomResponse;
import com.unitech.masterdata.dto.BomUpdateRequest;
import com.unitech.masterdata.dto.BomUploadRequest;
import com.unitech.masterdata.entity.Bom;
import com.unitech.masterdata.entity.BomItem;
import com.unitech.masterdata.entity.Component;
import com.unitech.masterdata.entity.ComponentSequence;
import com.unitech.masterdata.entity.Product;
import com.unitech.masterdata.exception.ApiException;
import com.unitech.masterdata.repository.BomItemRepository;
import com.unitech.masterdata.repository.BomRepository;
import com.unitech.masterdata.repository.ComponentRepository;
import com.unitech.masterdata.repository.ComponentSequenceRepository;
import com.unitech.masterdata.repository.ProductRepository;
import com.unitech.masterdata.util.ExcelUtil;
import com.unitech.masterdata.util.QRCodeUtil;

@Service
public class BomService {

    private static final Set<String> VALID_BOM_STATUSES = Set.of("DRAFT", "ACTIVE", "SUPERSEDED", "INACTIVE");
    private static final Set<String> DISCRETE_PIECE_UNITS = Set.of(
            "NO", "NOS", "PC", "PCS", "PCE", "EA", "EACH",
            "UNIT", "UNITS", "U", "SET", "SETS", "PAIR", "PAIRS",
            "PKT", "PACK", "PACKS", "BOX", "BOXES", "KIT", "KITS",
            "BAG", "BAGS", "CARD", "NUM", "QTY"
    );
    private static final int MAX_UNITS_PER_ROW = 500;

    private final BomRepository bomRepository;
    private final BomItemRepository bomItemRepository;
    private final ComponentRepository componentRepository;
    private final ProductRepository productRepository;
    private final ExcelUtil excelUtil;
    private final QRCodeUtil qrCodeUtil;
    private final MasterAuditService auditService;
    private final MasterIntegrationClient integrationClient;
    private final ComponentSequenceRepository componentSequenceRepository;

    public BomService(
            BomRepository bomRepository,
            BomItemRepository bomItemRepository,
            ComponentRepository componentRepository,
            ProductRepository productRepository,
            ExcelUtil excelUtil,
            QRCodeUtil qrCodeUtil,
            MasterAuditService auditService) {
        this(bomRepository, bomItemRepository, componentRepository, productRepository,
                excelUtil, qrCodeUtil, auditService, null, null);
    }

    public BomService(
            BomRepository bomRepository,
            BomItemRepository bomItemRepository,
            ComponentRepository componentRepository,
            ProductRepository productRepository,
            ExcelUtil excelUtil,
            QRCodeUtil qrCodeUtil,
            MasterAuditService auditService,
            ComponentSequenceRepository componentSequenceRepository) {
        this(bomRepository, bomItemRepository, componentRepository, productRepository,
                excelUtil, qrCodeUtil, auditService, null, componentSequenceRepository);
    }

    @Autowired
    public BomService(
            BomRepository bomRepository,
            BomItemRepository bomItemRepository,
            ComponentRepository componentRepository,
            ProductRepository productRepository,
            ExcelUtil excelUtil,
            QRCodeUtil qrCodeUtil,
            MasterAuditService auditService,
            MasterIntegrationClient integrationClient,
            ComponentSequenceRepository componentSequenceRepository) {
        this.bomRepository = bomRepository;
        this.bomItemRepository = bomItemRepository;
        this.componentRepository = componentRepository;
        this.productRepository = productRepository;
        this.excelUtil = excelUtil;
        this.qrCodeUtil = qrCodeUtil;
        this.auditService = auditService;
        this.integrationClient = integrationClient;
        this.componentSequenceRepository = componentSequenceRepository;
    }

    @Transactional(readOnly = true)
    public BomPreviewResponse previewBom(BomUploadRequest request, MultipartFile file) {
        String resolvedBomNumber = resolveBomNumber(request.getBomNumber());
        ParsedBomData parsed = parseAndValidate(request, resolvedBomNumber, file, false);
        return new BomPreviewResponse(
                parsed.errors.isEmpty(),
                resolvedBomNumber,
                parsed.resolvedPanelNumber,
                parsed.resolvedPlantNumber,
                request.getProductNumber(),
                isBlank(request.getRevision()) ? "1.0" : request.getRevision().trim(),
                parsed.rows.size(),
                parsed.totalPhysicalParts,
                parsed.errors,
                parsed.rows
        );
    }

    @Transactional
    public BomResponse uploadBom(BomUploadRequest request, MultipartFile file, String actorUsername) {
        if (integrationClient != null) {
            integrationClient.assertNoActiveProductionLock();
        }
        String resolvedBomNumber = resolveBomNumber(request.getBomNumber());
        if (bomRepository.existsByBomNumber(resolvedBomNumber)) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_BOM",
                    "BOM number already exists: " + resolvedBomNumber);
        }

        ParsedBomData parsed = parseAndValidate(request, resolvedBomNumber, file, true);
        if (!parsed.errors.isEmpty()) {
            boolean hasDuplicate = parsed.errors.stream()
                    .anyMatch(e -> "DUPLICATE_ITEM".equals(e.code()) || "DUPLICATE_COMPONENT".equals(e.code()));
            if (hasDuplicate && parsed.errors.size() == 1) {
                RowError first = parsed.errors.get(0);
                throw new ApiException(HttpStatus.CONFLICT, first.code(), first.message(),
                        Map.of("rowErrors", parsed.errors));
            }
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    parsed.errors.get(0).message(),
                    Map.of("rowErrors", parsed.errors));
        }

        if (bomRepository.existsByPanelNumberIgnoreCase(parsed.resolvedPanelNumber)) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_PANEL",
                    "Panel Number '" + parsed.resolvedPanelNumber + "' already exists. Please enter a unique Panel Number.");
        }

        String requestedStatus = isBlank(request.getStatus()) ? "ACTIVE" : request.getStatus().trim().toUpperCase();
        if (!VALID_BOM_STATUSES.contains(requestedStatus)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Invalid BOM status: " + requestedStatus);
        }

        Bom bom = new Bom();
        bom.setBomNumber(resolvedBomNumber);
        bom.setPanelNumber(parsed.resolvedPanelNumber);
        bom.setPlantNumber(parsed.resolvedPlantNumber);
        if (!isBlank(request.getProductNumber())) {
            bom.setProductNumber(request.getProductNumber().trim());
        }
        bom.setDescription(request.getDescription());
        bom.setRevision(isBlank(request.getRevision()) ? "1.0" : request.getRevision().trim());
        bom.setStatus(requestedStatus);
        bom.setUploadedBy(actorUsername);

        Set<String> allocatedInBatch = new HashSet<>();
        Map<String, Long> fallbackCounters = new HashMap<>();

        for (PreviewRow row : parsed.rows) {
            Component component = componentRepository
                    .findByComponentNumber(row.componentNumber())
                    .map(existing -> {
                        if (!existing.isActive()) {
                            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                                    "Component is inactive: " + existing.getComponentNumber());
                        }
                        return existing;
                    })
                    .orElseGet(() -> {
                        Component newComponent = new Component();
                        newComponent.setComponentNumber(row.componentNumber());
                        newComponent.setDescription(row.description());
                        newComponent.setUnit(row.unit());
                        newComponent.setActive(true);
                        return componentRepository.save(newComponent);
                    });

            String qrCodeId = allocateBatchChildPartIds(
                    row.componentNumber(), 1, allocatedInBatch, fallbackCounters).get(0);
            BomItem bomItem = new BomItem();
            bomItem.setBom(bom);
            bomItem.setItemNumber(row.itemNumber());
            bomItem.setLineItemNumber(row.itemNumber());
            bomItem.setUnitIndex(1);
            bomItem.setUnitTotal(1);
            bomItem.setRequiredLineQty(row.quantity());
            bomItem.setBatchQr(false);
            bomItem.setComponentNumber(row.componentNumber());
            bomItem.setDescription(row.description());
            bomItem.setQuantity(row.quantity());
            bomItem.setUnit(row.unit());
            bomItem.setComponent(component);
            bomItem.setQrCodeId(qrCodeId);
            bom.addItem(bomItem);
        }

        Bom savedBom = bomRepository.save(bom);
        auditService.record(actorUsername, "BOM_UPLOADED", "BOM", savedBom.getBomNumber(),
                "Uploaded BOM panel=" + savedBom.getPanelNumber()
                        + ", bomLines=" + parsed.rows.size()
                        + ", serializedParts=" + savedBom.getItems().size());
        if (integrationClient != null) {
            integrationClient.emitAuditEvent(
                    "BOM_UPLOADED",
                    "DRAFT",
                    "BOM_UPLOADED",
                    null,
                    null,
                    savedBom.getPanelNumber(),
                    "BOM " + savedBom.getBomNumber() + " uploaded (" + savedBom.getItems().size()
                            + " unique child part QR codes generated)");
        }
        return convertToResponse(savedBom);
    }

    @Transactional(readOnly = true)
    public BomResponse getBomById(Long id) {
        Bom bom = bomRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "BOM not found with ID: " + id));
        return convertToResponse(bom);
    }

    @Transactional(readOnly = true)
    public BomResponse getBomByNumber(String bomNumber) {
        Bom bom = bomRepository.findByBomNumber(bomNumber)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "BOM not found: " + bomNumber));
        return convertToResponse(bom);
    }

    @Transactional(readOnly = true)
    public List<BomResponse> getAllBoms() {
        return bomRepository.findAll().stream()
                .map(this::convertToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BomResponse> getBomsByPanelNumber(String panelNumber) {
        return bomRepository.findByPanelNumber(panelNumber).stream()
                .map(this::convertToResponse)
                .toList();
    }

    @Transactional
    public BomResponse updateBomStatus(Long id, String status, String actorUsername) {
        String normalized = status != null ? status.trim().toUpperCase() : "";
        if (!VALID_BOM_STATUSES.contains(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Invalid BOM status: " + status + ". Allowed: " + VALID_BOM_STATUSES);
        }
        Bom bom = bomRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "BOM not found with ID: " + id));
        String oldStatus = bom.getStatus();
        bom.setStatus(normalized);
        Bom saved = bomRepository.save(bom);
        auditService.record(actorUsername, "BOM_STATUS_CHANGED", "BOM", saved.getBomNumber(),
                "Status changed from " + oldStatus + " to " + normalized);
        return convertToResponse(saved);
    }

    @Transactional
    public BomResponse updateBom(Long id, BomUpdateRequest req, String actorUsername) {
        Bom bom = bomRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "BOM not found with ID: " + id));
        if (integrationClient != null && integrationClient.hasOrdersForBom(id)) {
            throw new ApiException(HttpStatus.CONFLICT, "BOM_IN_USE",
                    "Cannot edit BOM " + bom.getBomNumber()
                            + ": an active or completed order exists. Cancel the pending Store request first (before Store starts picking).");
        }

        Set<String> seenItemNumbers = new HashSet<>();
        Map<String, BomItem> existingByItemNumber = new HashMap<>();
        for (BomItem existingItem : bom.getItems()) {
            existingByItemNumber.put(existingItem.getItemNumber(), existingItem);
        }

        bom.setPanelNumber(req.getPanelNumber().trim());
        bom.setPlantNumber(isBlank(req.getPlantNumber()) ? "1000" : req.getPlantNumber().trim());
        bom.setRevision(isBlank(req.getRevision()) ? "1.0" : req.getRevision().trim());
        bom.setDescription(req.getDescription() != null ? req.getDescription().trim() : null);

        Set<String> allocatedInBatch = new HashSet<>();
        Map<String, Long> fallbackCounters = new HashMap<>();
        List<BomItem> updatedItems = new ArrayList<>();

        for (BomUpdateRequest.BomItemUpdate dto : req.getItems()) {
            String itemNo = dto.getItemNumber().trim();
            if (!seenItemNumbers.add(itemNo)) {
                throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_ITEM",
                        "Duplicate item number in BOM edit: " + itemNo);
            }
            String compNo = dto.getComponentNumber().trim();
            String desc = dto.getDescription().trim();
            String unit = dto.getUnit().trim();

            Component comp = componentRepository.findByComponentNumber(compNo)
                    .orElseGet(() -> {
                        Component c = new Component();
                        c.setComponentNumber(compNo);
                        c.setDescription(desc);
                        c.setUnit(unit);
                        c.setActive(true);
                        return componentRepository.save(c);
                    });

            BomItem item = existingByItemNumber.get(itemNo);
            if (item == null) {
                item = new BomItem();
                item.setBom(bom);
                item.setQrCodeId(allocateBatchChildPartIds(compNo, 1, allocatedInBatch, fallbackCounters).get(0));
                item.setLineItemNumber(itemNo);
                item.setUnitIndex(1);
                item.setUnitTotal(1);
                item.setRequiredLineQty(dto.getQuantity());
            }
            item.setItemNumber(itemNo);
            item.setComponentNumber(compNo);
            item.setDescription(desc);
            item.setQuantity(dto.getQuantity());
            item.setUnit(unit);
            item.setComponent(comp);
            updatedItems.add(item);
        }

        bom.getItems().clear();
        for (BomItem it : updatedItems) {
            bom.addItem(it);
        }
        Bom saved = bomRepository.save(bom);
        auditService.record(actorUsername, "BOM_UPDATED", "BOM", saved.getBomNumber(),
                "Updated BOM panel=" + saved.getPanelNumber() + ", items=" + saved.getItems().size());
        return convertToResponse(saved);
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public BomResponse configureQrModes(Long id, Map<String, Object> body, String actorUsername) {
        Bom bom = bomRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "BOM not found with ID: " + id));
        if (integrationClient != null && integrationClient.hasSubmittedOrdersForBom(id)) {
            throw new ApiException(HttpStatus.CONFLICT, "BOM_IN_USE",
                    "Cannot change QR mode after Request has been sent to Store.");
        }

        Map<String, Boolean> desiredMode = new HashMap<>();
        if (body != null && body.get("modes") instanceof List<?> rawModes) {
            for (Object entry : rawModes) {
                if (entry instanceof Map<?, ?> m && m.get("componentNumber") != null) {
                    String comp = String.valueOf(m.get("componentNumber")).trim().toUpperCase();
                    boolean batch = Boolean.parseBoolean(String.valueOf(m.get("batchQr")));
                    desiredMode.put(comp, batch);
                }
            }
        } else if (body != null && body.get("componentNumber") != null) {
            String comp = String.valueOf(body.get("componentNumber")).trim().toUpperCase();
            boolean batch = Boolean.parseBoolean(String.valueOf(body.get("batchQr")));
            desiredMode.put(comp, batch);
        }

        for (BomItem it : bom.getItems()) {
            String compKey = it.getComponentNumber() != null ? it.getComponentNumber().trim().toUpperCase() : "";
            if (desiredMode.containsKey(compKey)) {
                boolean requestedBatch = Boolean.TRUE.equals(desiredMode.get(compKey));
                BigDecimal lineQty = it.getRequiredLineQty() != null ? it.getRequiredLineQty() : it.getQuantity();
                if (requestedBatch && !supportsDuplicateQr(lineQty, it.getUnit())) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                            "Duplicate QR stickers are only allowed for discrete piece units (NOS, PCS, EA, etc.) with whole quantity >= 2 (item "
                                    + it.getComponentNumber() + ": " + lineQty + " " + it.getUnit() + ").");
                }
                it.setBatchQr(requestedBatch);
            }
        }

        Bom saved = bomRepository.save(bom);
        auditService.record(actorUsername, "BOM_QR_MODE_UPDATED", "BOM", saved.getBomNumber(),
                "Updated QR duplication flags across " + saved.getItems().size() + " BOM item(s)");
        return convertToResponse(saved);
    }

    private boolean supportsDuplicateQr(BigDecimal qty, String unit) {
        if (qty == null || qty.stripTrailingZeros().scale() > 0) {
            return false;
        }
        if (qty.compareTo(BigDecimal.valueOf(2)) < 0) {
            return false;
        }
        if (unit == null) {
            return false;
        }
        String normalized = unit.trim().toUpperCase().replaceAll("\\.+$", "");
        return DISCRETE_PIECE_UNITS.contains(normalized);
    }

    @Transactional
    public void deleteBom(Long id, String actorUsername) {
        Bom bom = bomRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "BOM not found with ID: " + id));
        if (integrationClient != null && integrationClient.hasOrdersForBom(id)) {
            throw new ApiException(HttpStatus.CONFLICT, "BOM_IN_USE",
                    "Cannot delete BOM " + bom.getBomNumber()
                            + ": an active or completed order exists. Cancel the pending Store request first (before Store starts picking).");
        }
        String bomNo = bom.getBomNumber();
        String panelNo = bom.getPanelNumber();
        bomRepository.delete(bom);
        auditService.record(actorUsername, "BOM_DELETED", "BOM", bomNo, "Deleted unused BOM " + bomNo);
        if (integrationClient != null) {
            integrationClient.emitAuditEvent("BOM_DELETED", "BOM_UPLOADED", "DELETED", null, null, panelNo,
                    "Deleted unused BOM " + bomNo);
        }
    }

    @Transactional(readOnly = true)
    public BomItemResponse getBomItemByQrCodeId(String qrCodeId) {
        BomItem item = bomItemRepository.findByQrCodeId(qrCodeId.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QR_NOT_FOUND",
                        "Component QR code not found: " + qrCodeId));

        return toItemResponse(item.getBom(), item);
    }

    public String generateQrImage(String text) {
        if (isBlank(text) || text.trim().length() > 512) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "QR text must be between 1 and 512 characters.");
        }
        return qrCodeUtil.generateQRCode(text.trim(), 240, 1);
    }

    private String resolveBomNumber(String raw) {
        if (!isBlank(raw)) {
            return raw.trim();
        }
        String datePart = DateTimeFormatter.BASIC_ISO_DATE.format(LocalDate.now(ZoneOffset.UTC));
        return "BOM-" + datePart + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
    }

    private ParsedBomData parseAndValidate(
            BomUploadRequest request, String resolvedBomNumber, MultipartFile file, boolean throwOnFormat) {
        List<RowError> errors = new ArrayList<>();
        if (file == null || file.isEmpty()) {
            if (throwOnFormat) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Please upload an Excel (.xlsx) file.");
            }
            errors.add(new RowError(0, "file", "VALIDATION_ERROR", "Please upload an Excel (.xlsx) file."));
            return new ParsedBomData(request.getPanelNumber(), "1000", 0, List.of(), errors);
        }

        String fileName = file.getOriginalFilename();
        if (fileName == null || !fileName.toLowerCase().endsWith(".xlsx")) {
            if (throwOnFormat) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "Only Excel (.xlsx) files are allowed.");
            }
            errors.add(new RowError(0, "file", "VALIDATION_ERROR", "Only Excel (.xlsx) files are allowed."));
            return new ParsedBomData(request.getPanelNumber(), "1000", 0, List.of(), errors);
        }

        if (!isBlank(request.getProductNumber())) {
            Product product = productRepository.findByProductNumber(request.getProductNumber().trim())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                            "Selected product not found: " + request.getProductNumber()));
            if (!product.isActive()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "Selected product is inactive: " + product.getProductNumber());
            }
        }

        List<List<String>> rows = excelUtil.readExcel(file);
        int headerRowIndex = findHeaderRow(rows);
        if (headerRowIndex == -1) {
            String msg = "Required Excel columns not found. Expected: Panel Number (or form input), Component ID, Component Description, Required Quantity, Unit.";
            if (throwOnFormat) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", msg);
            }
            errors.add(new RowError(0, "header", "VALIDATION_ERROR", msg));
            return new ParsedBomData(request.getPanelNumber(), "1000", 0, List.of(), errors);
        }

        Map<String, Integer> columns = mapColumns(rows.get(headerRowIndex));
        List<String> missingCols = findMissingRequiredColumns(columns);
        if (!missingCols.isEmpty()) {
            String msg = "Required Excel column(s) missing: " + String.join(", ", missingCols);
            if (throwOnFormat) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", msg);
            }
            errors.add(new RowError(headerRowIndex + 1, "columns", "VALIDATION_ERROR", msg));
            return new ParsedBomData(request.getPanelNumber(), "1000", 0, List.of(), errors);
        }

        List<PreviewRow> parsedRows = new ArrayList<>();
        Set<String> itemNumbers = new HashSet<>();
        Set<String> componentNumbers = new HashSet<>();

        String resolvedPlant = !isBlank(request.getPlantNumber()) ? request.getPlantNumber().trim() : "1000";
        String resolvedPanel = !isBlank(request.getPanelNumber()) ? request.getPanelNumber().trim() : null;
        boolean formPanelProvided = resolvedPanel != null;
        boolean hasPanelColumn = columns.containsKey("panel");
        int totalPhysicalParts = 0;

        if (!throwOnFormat && bomRepository.existsByBomNumber(resolvedBomNumber)) {
            errors.add(new RowError(0, "bomNumber", "DUPLICATE_BOM",
                    "BOM number already exists: " + resolvedBomNumber));
        }

        int seqItemCounter = 0;
        for (int i = headerRowIndex + 1; i < rows.size(); i++) {
            int excelRowNum = i + 1;
            List<String> row = rows.get(i);

            String rowPanel = getCell(row, columns, "panel");
            String rowPlant = getCell(row, columns, "plant");
            String itemNumber = getCell(row, columns, "item");
            String componentNumber = getCell(row, columns, "component");
            String description = getCell(row, columns, "description");
            String quantityText = getCell(row, columns, "quantity");
            String unit = getCell(row, columns, "unit");

            if (isBlank(rowPanel) && isBlank(rowPlant) && isBlank(itemNumber) && isBlank(componentNumber)
                    && isBlank(description) && isBlank(quantityText) && isBlank(unit)) {
                continue;
            }

            seqItemCounter++;
            if (isBlank(itemNumber)) {
                itemNumber = String.format("%04d", seqItemCounter * 10);
            } else if (!itemNumbers.add(itemNumber)) {
                errors.add(new RowError(excelRowNum, "itemNumber", "DUPLICATE_ITEM",
                        "Row " + excelRowNum + ": Duplicate Item Number '" + itemNumber + "'"));
            }

            if (hasPanelColumn && isBlank(rowPanel) && isBlank(resolvedPanel)) {
                errors.add(new RowError(excelRowNum, "panelNumber", "VALIDATION_ERROR",
                        "Row " + excelRowNum + ": Panel Number cannot be empty"));
            } else if (!formPanelProvided && !isBlank(rowPanel)) {
                if (resolvedPanel == null) {
                    resolvedPanel = rowPanel;
                } else if (!resolvedPanel.equalsIgnoreCase(rowPanel)) {
                    errors.add(new RowError(excelRowNum, "panelNumber", "VALIDATION_ERROR",
                            "Row " + excelRowNum + ": Panel Number '" + rowPanel + "' does not match '" + resolvedPanel + "'"));
                }
            }

            if (!isBlank(rowPlant)) {
                resolvedPlant = rowPlant;
            }

            if (isBlank(componentNumber)) {
                errors.add(new RowError(excelRowNum, "componentNumber", "VALIDATION_ERROR",
                        "Row " + excelRowNum + ": Component ID is required"));
            } else if (!componentNumbers.add(componentNumber.toUpperCase())) {
                errors.add(new RowError(excelRowNum, "componentNumber", "DUPLICATE_COMPONENT",
                        "Row " + excelRowNum + ": Duplicate Component ID '" + componentNumber + "'"));
            }

            if (isBlank(description)) {
                errors.add(new RowError(excelRowNum, "description", "VALIDATION_ERROR",
                        "Row " + excelRowNum + ": Component Description cannot be empty"));
            }

            BigDecimal quantity = null;
            if (isBlank(quantityText)) {
                errors.add(new RowError(excelRowNum, "quantity", "VALIDATION_ERROR",
                        "Row " + excelRowNum + ": Required Quantity cannot be empty"));
            } else {
                try {
                    quantity = excelUtil.getQuantity(quantityText);
                    if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
                        errors.add(new RowError(excelRowNum, "quantity", "VALIDATION_ERROR",
                                "Row " + excelRowNum + ": Required Quantity must be a positive number (> 0)"));
                    } else if (isWholeNumber(quantity) && quantity.compareTo(BigDecimal.valueOf(MAX_UNITS_PER_ROW)) > 0) {
                        errors.add(new RowError(excelRowNum, "quantity", "VALIDATION_ERROR",
                                "Row " + excelRowNum + ": Required Quantity exceeds " + MAX_UNITS_PER_ROW + " stickers per line"));
                    } else {
                        totalPhysicalParts += countPhysicalUnits(quantity);
                    }
                } catch (IllegalArgumentException ex) {
                    errors.add(new RowError(excelRowNum, "quantity", "VALIDATION_ERROR",
                            "Row " + excelRowNum + ": Invalid numeric quantity '" + quantityText + "'"));
                }
            }

            if (isBlank(unit)) {
                errors.add(new RowError(excelRowNum, "unit", "VALIDATION_ERROR",
                        "Row " + excelRowNum + ": Unit cannot be empty"));
            }

            parsedRows.add(new PreviewRow(
                    excelRowNum,
                    !isBlank(rowPanel) ? rowPanel : resolvedPanel,
                    !isBlank(rowPlant) ? rowPlant : resolvedPlant,
                    itemNumber,
                    componentNumber,
                    description,
                    quantity,
                    unit));
        }

        if (parsedRows.isEmpty()) {
            errors.add(new RowError(0, "file", "VALIDATION_ERROR", "Excel file contains no component rows."));
        }
        if (isBlank(resolvedPanel)) {
            errors.add(new RowError(0, "panelNumber", "VALIDATION_ERROR",
                    "Panel Number cannot be empty (provide in Excel 'Panel Number' column or upload form)."));
        }

        return new ParsedBomData(resolvedPanel, resolvedPlant, totalPhysicalParts, parsedRows, errors);
    }

    private int countPhysicalUnits(BigDecimal quantity) {
        if (quantity == null) return 1;
        if (isWholeNumber(quantity)) {
            int val = quantity.intValue();
            return Math.max(1, val);
        }
        return 1;
    }

    private boolean isWholeNumber(BigDecimal val) {
        return val != null && val.stripTrailingZeros().scale() <= 0;
    }

    private List<String> allocateBatchChildPartIds(
            String componentNumber,
            int count,
            Set<String> allocatedInBatch,
            Map<String, Long> fallbackCounters) {
        String normalized = componentNumber.trim().toUpperCase().replaceAll("[^A-Z0-9._-]", "-");
        if (normalized.length() > 80) {
            normalized = normalized.substring(0, 80);
        }

        ComponentSequence seqEntity = null;
        long seqVal;
        if (componentSequenceRepository != null) {
            seqEntity = componentSequenceRepository.findForUpdate(normalized).orElse(null);
            if (seqEntity == null) {
                seqEntity = new ComponentSequence(normalized, 1L);
            }
            seqVal = Math.max(seqEntity.getNextSeq(), fallbackCounters.getOrDefault(normalized, 1L));
        } else {
            seqVal = fallbackCounters.getOrDefault(normalized, 1L);
        }

        List<String> allocated = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String candidate;
            do {
                candidate = normalized + "-" + String.format("%04d", seqVal);
                seqVal++;
            } while (bomItemRepository.existsByQrCodeId(candidate) || allocatedInBatch.contains(candidate));
            allocatedInBatch.add(candidate);
            allocated.add(candidate);
        }

        fallbackCounters.put(normalized, seqVal);
        if (seqEntity != null && componentSequenceRepository != null) {
            seqEntity.setNextSeq(seqVal);
            componentSequenceRepository.save(seqEntity);
        }
        return allocated;
    }

    private BomItemResponse toItemResponse(Bom bom, BomItem item) {
        String qrBase64 = qrCodeUtil.generateQRCode(item.getQrCodeId(), 300, 1);
        BomItemResponse response = new BomItemResponse(
                item.getId(),
                bom.getId(),
                bom.getBomNumber(),
                bom.getPanelNumber(),
                bom.getPlantNumber(),
                bom.getProductNumber(),
                bom.getRevision(),
                bom.getStatus(),
                item.getItemNumber(),
                item.getComponentNumber(),
                item.getDescription(),
                item.getQuantity(),
                item.getUnit(),
                item.getQrCodeId(),
                qrBase64
        );
        response.setLineItemNumber(item.getLineItemNumber());
        response.setUnitIndex(item.getUnitIndex());
        response.setUnitTotal(item.getUnitTotal());
        response.setRequiredLineQty(item.getRequiredLineQty());
        response.setBatchQr(item.isBatchQr());
        response.setCompactQrCodeBase64(qrBase64);
        return response;
    }

    private BomResponse convertToResponse(Bom bom) {
        List<BomItemResponse> itemResponses = new ArrayList<>();
        for (BomItem item : bom.getItems()) {
            itemResponses.add(toItemResponse(bom, item));
        }

        return new BomResponse(
                bom.getId(),
                bom.getBomNumber(),
                bom.getPanelNumber(),
                bom.getPlantNumber(),
                bom.getProductNumber(),
                bom.getDescription(),
                bom.getRevision(),
                bom.getStatus(),
                bom.getUploadedBy(),
                bom.getUploadedAt(),
                itemResponses
        );
    }

    private int findHeaderRow(List<List<String>> rows) {
        for (int i = 0; i < rows.size(); i++) {
            Map<String, Integer> columns = mapColumns(rows.get(i));
            if (columns.containsKey("component") && (columns.containsKey("description") || columns.containsKey("quantity"))) {
                return i;
            }
        }
        return -1;
    }

    private Map<String, Integer> mapColumns(List<String> header) {
        Map<String, Integer> columns = new HashMap<>();
        for (int i = 0; i < header.size(); i++) {
            String value = normalize(header.get(i));
            if (value.equals("panelnumber") || value.equals("panelno") || value.equals("panel") || value.equals("productpanelnumber")) {
                columns.put("panel", i);
            } else if (value.equals("plant") || value.contains("plantnumber") || value.equals("plantno") || value.equals("werks")) {
                columns.put("plant", i);
            } else if (value.contains("itemnumber") || value.equals("itemno") || value.equals("item")) {
                columns.put("item", i);
            } else if (value.equals("componentid") || value.contains("componentnumber") || value.equals("componentno") || value.equals("component") || value.equals("partno") || value.equals("partnumber")) {
                columns.put("component", i);
            } else if (value.contains("componentdescription") || value.contains("objectdescription") || value.equals("description") || value.equals("desc")) {
                columns.put("description", i);
            } else if (value.contains("requiredquantity") || value.equals("requiredqty") || value.contains("compqty") || value.equals("quantity") || value.equals("qty")) {
                columns.put("quantity", i);
            } else if (value.contains("componentuom") || value.equals("uom") || value.equals("unit")) {
                columns.put("unit", i);
            }
        }
        return columns;
    }

    private List<String> findMissingRequiredColumns(Map<String, Integer> columns) {
        List<String> missing = new ArrayList<>();
        if (!columns.containsKey("component")) missing.add("Component ID");
        if (!columns.containsKey("description")) missing.add("Component Description");
        if (!columns.containsKey("quantity")) missing.add("Required Quantity");
        if (!columns.containsKey("unit")) missing.add("Unit");
        return missing;
    }

    private String getCell(List<String> row, Map<String, Integer> columns, String columnName) {
        Integer index = columns.get(columnName);
        if (index == null || index >= row.size()) {
            return "";
        }
        String value = row.get(index);
        return value == null ? "" : value.trim();
    }

    private String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.toLowerCase().replaceAll("[^a-z0-9]", "");
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private record ParsedBomData(
            String resolvedPanelNumber,
            String resolvedPlantNumber,
            int totalPhysicalParts,
            List<PreviewRow> rows,
            List<RowError> errors) {}
}
