package com.unitech.store.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.store.entity.StoreMaterialRequest;

public interface StoreMaterialRequestRepository extends JpaRepository<StoreMaterialRequest, Long> {
    Optional<StoreMaterialRequest> findByProductionOrderId(Long productionOrderId);
    List<StoreMaterialRequest> findAllByOrderByRequestedAtDesc();
    List<StoreMaterialRequest> findAllByOrderByRequestedAtAscIdAsc();
    List<StoreMaterialRequest> findByStatusOrderByRequestedAtDesc(String status);
}
