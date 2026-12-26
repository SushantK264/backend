package com.unitech.traceability.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.traceability.entity.EnterpriseAuditEvent;

public interface EnterpriseAuditEventRepository extends JpaRepository<EnterpriseAuditEvent, Long> {
    List<EnterpriseAuditEvent> findAllByOrderByOccurredAtDesc();
    List<EnterpriseAuditEvent> findByRequestNumberOrderByOccurredAtDesc(String requestNumber);
    List<EnterpriseAuditEvent> findByProductSerialNumberOrderByOccurredAtDesc(String productSerialNumber);
}
