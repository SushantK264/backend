package com.unitech.masterdata.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.unitech.masterdata.dto.SupplierRequest;
import com.unitech.masterdata.entity.Supplier;
import com.unitech.masterdata.exception.ApiException;
import com.unitech.masterdata.repository.SupplierRepository;

@Service
@Transactional
public class SupplierService {

    private final SupplierRepository supplierRepository;
    private final MasterAuditService auditService;

    public SupplierService(SupplierRepository supplierRepository, MasterAuditService auditService) {
        this.supplierRepository = supplierRepository;
        this.auditService = auditService;
    }

    public Supplier createSupplier(SupplierRequest request) {
        if (supplierRepository.existsBySupplierCode(request.getSupplierCode())) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Supplier code already exists");
        }
        Supplier supplier = new Supplier();
        supplier.setSupplierCode(request.getSupplierCode().trim());
        supplier.setSupplierName(request.getSupplierName().trim());
        supplier.setContactPerson(request.getContactPerson());
        supplier.setPhone(request.getPhone());
        supplier.setEmail(request.getEmail());
        supplier.setAddress(request.getAddress());
        Supplier saved = supplierRepository.save(supplier);
        auditService.record("MASTER_ADMIN", "SUPPLIER_CREATED", "SUPPLIER", saved.getSupplierCode(),
                saved.getSupplierName());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Supplier> getAllSuppliers() {
        return supplierRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Supplier getSupplierById(Long id) {
        return supplierRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Supplier not found: " + id));
    }

    @Transactional(readOnly = true)
    public Supplier getSupplierByCode(String supplierCode) {
        return supplierRepository.findBySupplierCode(supplierCode)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Supplier not found: " + supplierCode));
    }

    public Supplier updateSupplier(Long id, SupplierRequest request) {
        Supplier supplier = getSupplierById(id);
        supplierRepository.findBySupplierCode(request.getSupplierCode())
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Supplier code already exists");
                });
        supplier.setSupplierCode(request.getSupplierCode().trim());
        supplier.setSupplierName(request.getSupplierName().trim());
        supplier.setContactPerson(request.getContactPerson());
        supplier.setPhone(request.getPhone());
        supplier.setEmail(request.getEmail());
        supplier.setAddress(request.getAddress());
        Supplier saved = supplierRepository.save(supplier);
        auditService.record("MASTER_ADMIN", "SUPPLIER_UPDATED", "SUPPLIER", saved.getSupplierCode(),
                saved.getSupplierName());
        return saved;
    }

    public Supplier updateSupplierStatus(Long id, boolean active) {
        Supplier supplier = getSupplierById(id);
        supplier.setActive(active);
        Supplier saved = supplierRepository.save(supplier);
        auditService.record("MASTER_ADMIN", "SUPPLIER_STATUS_CHANGED", "SUPPLIER", saved.getSupplierCode(),
                "active=" + active);
        return saved;
    }
}
