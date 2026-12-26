package com.unitech.production.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.unitech.production.entity.ProductionOrder;

import jakarta.persistence.LockModeType;

public interface ProductionOrderRepository extends JpaRepository<ProductionOrder, Long> {
    Optional<ProductionOrder> findByOrderNumber(String orderNumber);
    boolean existsByOrderNumber(String orderNumber);
    boolean existsByPanelNumberIgnoreCase(String panelNumber);
    boolean existsByBomId(Long bomId);
    List<ProductionOrder> findByBomId(Long bomId);
    List<ProductionOrder> findByStatusInOrderByCreatedAtAscIdAsc(Collection<String> statuses);
    List<ProductionOrder> findAllByOrderByCreatedAtDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM ProductionOrder o WHERE o.id = :id")
    Optional<ProductionOrder> findByIdForUpdate(@Param("id") Long id);
}
