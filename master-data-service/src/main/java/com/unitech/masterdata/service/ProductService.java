package com.unitech.masterdata.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.unitech.masterdata.dto.ProductRequest;
import com.unitech.masterdata.entity.Product;
import com.unitech.masterdata.exception.ApiException;
import com.unitech.masterdata.repository.ProductRepository;

@Service
@Transactional
public class ProductService {

    private final ProductRepository productRepository;
    private final MasterAuditService auditService;

    public ProductService(ProductRepository productRepository, MasterAuditService auditService) {
        this.productRepository = productRepository;
        this.auditService = auditService;
    }

    public Product createProduct(ProductRequest request) {
        if (productRepository.existsByProductNumber(request.getProductNumber())) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Product number already exists");
        }
        Product product = new Product();
        product.setProductNumber(request.getProductNumber().trim());
        product.setProductName(request.getProductName().trim());
        product.setDescription(request.getDescription());
        Product saved = productRepository.save(product);
        auditService.record("MASTER_ADMIN", "PRODUCT_CREATED", "PRODUCT", saved.getProductNumber(), saved.getProductName());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Product> getAllProducts() {
        return productRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Product getProductById(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Product not found: " + id));
    }

    @Transactional(readOnly = true)
    public Product getProductByNumber(String productNumber) {
        return productRepository.findByProductNumber(productNumber)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Product not found: " + productNumber));
    }

    public Product updateProduct(Long id, ProductRequest request) {
        Product product = getProductById(id);
        productRepository.findByProductNumber(request.getProductNumber())
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Product number already exists");
                });
        product.setProductNumber(request.getProductNumber().trim());
        product.setProductName(request.getProductName().trim());
        product.setDescription(request.getDescription());
        Product saved = productRepository.save(product);
        auditService.record("MASTER_ADMIN", "PRODUCT_UPDATED", "PRODUCT", saved.getProductNumber(), saved.getProductName());
        return saved;
    }

    public Product updateProductStatus(Long id, boolean active) {
        Product product = getProductById(id);
        product.setActive(active);
        Product saved = productRepository.save(product);
        auditService.record("MASTER_ADMIN", "PRODUCT_STATUS_CHANGED", "PRODUCT", saved.getProductNumber(),
                "active=" + active);
        return saved;
    }
}
