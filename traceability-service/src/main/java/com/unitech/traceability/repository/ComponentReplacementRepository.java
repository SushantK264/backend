package com.unitech.traceability.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.traceability.entity.ComponentReplacement;

public interface ComponentReplacementRepository extends JpaRepository<ComponentReplacement, Long> {
    boolean existsByReplacementChildPartId(String replacementChildPartId);
    List<ComponentReplacement> findByFinishedProductIdOrderByReplacementDateDesc(Long finishedProductId);
}
