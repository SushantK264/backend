package com.unitech.masterdata.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.unitech.masterdata.entity.MasterAuditLog;
import com.unitech.masterdata.repository.MasterAuditLogRepository;

@Service
public class MasterAuditService {

    private final MasterAuditLogRepository auditLogRepository;

    public MasterAuditService(MasterAuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public void record(String actor, String action, String entityType, String entityId, String details) {
        MasterAuditLog log = new MasterAuditLog();
        log.setActorUsername(actor != null && !actor.isBlank() ? actor : "SYSTEM");
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setDetails(details);
        auditLogRepository.save(log);
    }

    @Transactional(readOnly = true)
    public List<MasterAuditLog> getRecentLogs() {
        return auditLogRepository.findTop200ByOrderByOccurredAtDesc();
    }
}
