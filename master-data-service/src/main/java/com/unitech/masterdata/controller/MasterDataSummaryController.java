package com.unitech.masterdata.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.unitech.masterdata.entity.Bom;
import com.unitech.masterdata.entity.Component;
import com.unitech.masterdata.entity.MasterAuditLog;
import com.unitech.masterdata.entity.Product;
import com.unitech.masterdata.entity.Supplier;
import com.unitech.masterdata.repository.BomItemRepository;
import com.unitech.masterdata.repository.BomRepository;
import com.unitech.masterdata.repository.ComponentRepository;
import com.unitech.masterdata.repository.ProductRepository;
import com.unitech.masterdata.repository.SupplierRepository;
import com.unitech.masterdata.service.MasterAuditService;

@RestController
@RequestMapping("/api/master-data")
public class MasterDataSummaryController {

    private final ProductRepository productRepository;
    private final ComponentRepository componentRepository;
    private final SupplierRepository supplierRepository;
    private final BomRepository bomRepository;
    private final BomItemRepository bomItemRepository;
    private final MasterAuditService auditService;

    public MasterDataSummaryController(
            ProductRepository productRepository,
            ComponentRepository componentRepository,
            SupplierRepository supplierRepository,
            BomRepository bomRepository,
            BomItemRepository bomItemRepository,
            MasterAuditService auditService) {
        this.productRepository = productRepository;
        this.componentRepository = componentRepository;
        this.supplierRepository = supplierRepository;
        this.bomRepository = bomRepository;
        this.bomItemRepository = bomItemRepository;
        this.auditService = auditService;
    }

    @GetMapping("/summary")
    public ResponseEntity<Map<String, Object>> getSummary() {
        List<Product> products = productRepository.findAll();
        List<Component> components = componentRepository.findAll();
        List<Supplier> suppliers = supplierRepository.findAll();
        List<Bom> boms = bomRepository.findAll();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalProducts", products.size());
        summary.put("activeProducts", products.stream().filter(Product::isActive).count());
        summary.put("totalComponents", components.size());
        summary.put("activeComponents", components.stream().filter(Component::isActive).count());
        summary.put("totalSuppliers", suppliers.size());
        summary.put("activeSuppliers", suppliers.stream().filter(Supplier::isActive).count());
        summary.put("totalBoms", boms.size());
        summary.put("activeBoms", boms.stream().filter(b -> "ACTIVE".equalsIgnoreCase(b.getStatus())).count());
        summary.put("totalBomItems", bomItemRepository.count());
        return ResponseEntity.ok(summary);
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<List<MasterAuditLog>> getAuditLogs() {
        return ResponseEntity.ok(auditService.getRecentLogs());
    }
}
