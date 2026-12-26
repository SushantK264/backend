package com.unitech.traceability.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.traceability.entity.TraceabilityLookupLog;

public interface TraceabilityLookupLogRepository extends JpaRepository<TraceabilityLookupLog, Long> {
    List<TraceabilityLookupLog> findTop50ByOrderByLookedUpAtDesc();
}
