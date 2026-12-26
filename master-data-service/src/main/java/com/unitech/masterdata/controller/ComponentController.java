
package com.unitech.masterdata.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.unitech.masterdata.dto.ComponentRequest;
import com.unitech.masterdata.entity.Component;
import com.unitech.masterdata.service.ComponentService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/components")
public class ComponentController {

    private final ComponentService componentService;

    public ComponentController(ComponentService componentService) {
        this.componentService = componentService;
    }

    @PostMapping
    public ResponseEntity<Component> createComponent(
            @Valid @RequestBody ComponentRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(componentService.createComponent(request));
    }

    @GetMapping
    public ResponseEntity<List<Component>> getAllComponents() {
        return ResponseEntity.ok(componentService.getAllComponents());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Component> getComponentById(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                componentService.getComponentById(id));
    }

    // Get Component By Component Number
    @GetMapping("/number/{componentNumber}")
    public ResponseEntity<Component> getComponentByNumber(
            @PathVariable String componentNumber) {

        return ResponseEntity.ok(
                componentService.getComponentByNumber(componentNumber));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Component> updateComponent(
            @PathVariable Long id,
            @Valid @RequestBody ComponentRequest request) {

        return ResponseEntity.ok(
                componentService.updateComponent(id, request));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<Component> updateComponentStatus(
            @PathVariable Long id,
            @RequestParam boolean active) {

        return ResponseEntity.ok(
                componentService.updateComponentStatus(id, active));
    }
}
