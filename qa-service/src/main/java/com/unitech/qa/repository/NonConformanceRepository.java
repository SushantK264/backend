package com.unitech.qa.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.qa.entity.NonConformance;

public interface NonConformanceRepository extends JpaRepository<NonConformance, Long> {
    List<NonConformance> findByProductionOrderIdOrderByCreatedAtDesc(Long productionOrderId);
    List<NonConformance> findAllByOrderByCreatedAtDesc();
}
