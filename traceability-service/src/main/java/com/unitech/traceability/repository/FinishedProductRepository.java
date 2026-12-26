package com.unitech.traceability.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.traceability.entity.FinishedProduct;

public interface FinishedProductRepository extends JpaRepository<FinishedProduct, Long> {
    Optional<FinishedProduct> findByProductUid(String productUid);
    Optional<FinishedProduct> findByMainQrId(String mainQrId);
    Optional<FinishedProduct> findByProductionOrderId(Long productionOrderId);
    Optional<FinishedProduct> findByProductionOrderNumber(String productionOrderNumber);
    Optional<FinishedProduct> findByIdempotencyKey(String idempotencyKey);
    List<FinishedProduct> findByPanelNumberOrderByCreatedAtDesc(String panelNumber);
    List<FinishedProduct> findAllByOrderByCreatedAtDesc();
    boolean existsByProductionOrderId(Long productionOrderId);
    boolean existsByProductUid(String productUid);
    boolean existsByMainQrId(String mainQrId);
}
