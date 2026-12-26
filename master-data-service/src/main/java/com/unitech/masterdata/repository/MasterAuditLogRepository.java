package com.unitech.masterdata.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.masterdata.entity.MasterAuditLog;

public interface MasterAuditLogRepository extends JpaRepository<MasterAuditLog, Long> {
    List<MasterAuditLog> findTop200ByOrderByOccurredAtDesc();
}
