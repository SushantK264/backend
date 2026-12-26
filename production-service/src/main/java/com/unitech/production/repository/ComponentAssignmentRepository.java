package com.unitech.production.repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.unitech.production.entity.ComponentAssignment;

public interface ComponentAssignmentRepository extends JpaRepository<ComponentAssignment, Long> {
    Optional<ComponentAssignment> findByIdempotencyKey(String idempotencyKey);
    List<ComponentAssignment> findByProductionOrderIdOrderByScannedAtAsc(Long productionOrderId);
    List<ComponentAssignment> findByProductionOrderIdAndQrCodeIdAndStatus(Long productionOrderId, String qrCodeId, String status);
    boolean existsByProductionOrderIdAndQrCodeIdAndStatus(Long productionOrderId, String qrCodeId, String status);
    boolean existsByQrCodeIdAndStatus(String qrCodeId, String status);
    boolean existsByStationId(Long stationId);
    void deleteByProductionOrderId(Long productionOrderId);

    @Query("SELECT DISTINCT a.stationId FROM ComponentAssignment a WHERE a.stationId IS NOT NULL")
    Set<Long> findDistinctUsedStationIds();
}
