package com.unitech.auth.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.auth.entity.AuditLog;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findTop200ByOrderByOccurredAtDesc();
}
