package com.unitech.qa.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.qa.entity.QaInspection;

public interface QaInspectionRepository extends JpaRepository<QaInspection, Long> {
    List<QaInspection> findByProductionOrderIdOrderByAttemptNumberAsc(Long productionOrderId);
    List<QaInspection> findAllByOrderByInspectedAtDesc();
}
