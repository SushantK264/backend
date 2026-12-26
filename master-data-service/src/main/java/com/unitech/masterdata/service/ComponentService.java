package com.unitech.masterdata.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.unitech.masterdata.dto.ComponentRequest;
import com.unitech.masterdata.entity.Component;
import com.unitech.masterdata.exception.ApiException;
import com.unitech.masterdata.repository.ComponentRepository;

@Service
@Transactional
public class ComponentService {

    private final ComponentRepository componentRepository;
    private final MasterAuditService auditService;

    public ComponentService(ComponentRepository componentRepository, MasterAuditService auditService) {
        this.componentRepository = componentRepository;
        this.auditService = auditService;
    }

    public Component createComponent(ComponentRequest request) {
        if (componentRepository.existsByComponentNumber(request.getComponentNumber())) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Component number already exists");
        }
        Component component = new Component();
        component.setComponentNumber(request.getComponentNumber().trim());
        component.setDescription(request.getDescription().trim());
        component.setUnit(request.getUnit().trim());
        Component saved = componentRepository.save(component);
        auditService.record("MASTER_ADMIN", "COMPONENT_CREATED", "COMPONENT", saved.getComponentNumber(),
                saved.getDescription());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Component> getAllComponents() {
        return componentRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Component getComponentById(Long id) {
        return componentRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Component not found: " + id));
    }

    @Transactional(readOnly = true)
    public Component getComponentByNumber(String componentNumber) {
        return componentRepository.findByComponentNumber(componentNumber)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Component not found: " + componentNumber));
    }

    public Component updateComponent(Long id, ComponentRequest request) {
        Component component = getComponentById(id);
        componentRepository.findByComponentNumber(request.getComponentNumber())
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Component number already exists");
                });
        component.setComponentNumber(request.getComponentNumber().trim());
        component.setDescription(request.getDescription().trim());
        component.setUnit(request.getUnit().trim());
        Component saved = componentRepository.save(component);
        auditService.record("MASTER_ADMIN", "COMPONENT_UPDATED", "COMPONENT", saved.getComponentNumber(),
                saved.getDescription());
        return saved;
    }

    public Component updateComponentStatus(Long id, boolean active) {
        Component component = getComponentById(id);
        component.setActive(active);
        Component saved = componentRepository.save(component);
        auditService.record("MASTER_ADMIN", "COMPONENT_STATUS_CHANGED", "COMPONENT", saved.getComponentNumber(),
                "active=" + active);
        return saved;
    }
}
