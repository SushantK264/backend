package com.unitech.production.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.production.entity.ProductionEvent;

public interface ProductionEventRepository extends JpaRepository<ProductionEvent, Long> {
    List<ProductionEvent> findByOrderIdOrderByEventTimeAsc(Long orderId);
    void deleteByOrderId(Long orderId);
}
