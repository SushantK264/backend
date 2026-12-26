package com.unitech.store.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.store.entity.MaterialIssue;

public interface MaterialIssueRepository extends JpaRepository<MaterialIssue, Long> {

    Optional<MaterialIssue> findByIdempotencyKey(String idempotencyKey);

    List<MaterialIssue> findByProductionOrderIdOrderByIssuedAtDesc(Long productionOrderId);

    List<MaterialIssue> findByProductionOrderIdAndComponentNumber(Long productionOrderId, String componentNumber);

    List<MaterialIssue> findAllByOrderByIssuedAtDesc();
}
