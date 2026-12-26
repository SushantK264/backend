package com.unitech.auth.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.unitech.auth.dto.UpdateUserRequest;
import com.unitech.auth.dto.UserResponse;
import com.unitech.auth.entity.AuditLog;
import com.unitech.auth.entity.User;
import com.unitech.auth.service.AuditService;
import com.unitech.auth.service.UserService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin")
public class UserManagementController {

    private final UserService userService;
    private final AuditService auditService;

    public UserManagementController(UserService userService, AuditService auditService) {
        this.userService = userService;
        this.auditService = auditService;
    }

    @PostMapping("/users")
    public ResponseEntity<UserResponse> createUser(
            @Valid @RequestBody User user,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "MASTER_ADMIN";
        User savedUser = userService.createUser(user, actor);
        return ResponseEntity.status(HttpStatus.CREATED).body(new UserResponse(savedUser));
    }

    @GetMapping("/users")
    public ResponseEntity<List<UserResponse>> getAllUsers() {
        return ResponseEntity.ok(userService.getAllUsers());
    }

    @GetMapping("/users/{id}")
    public ResponseEntity<UserResponse> getUserById(@PathVariable Long id) {
        return ResponseEntity.ok(userService.getUserById(id));
    }

    @PutMapping("/users/{id}")
    public ResponseEntity<UserResponse> updateUser(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserRequest request,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "MASTER_ADMIN";
        return ResponseEntity.ok(userService.updateUser(id, request, actor));
    }

    @PatchMapping("/users/{id}/status")
    public ResponseEntity<UserResponse> updateUserStatus(
            @PathVariable Long id,
            @RequestParam boolean active,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "MASTER_ADMIN";
        return ResponseEntity.ok(userService.updateUserStatus(id, active, actor));
    }

    @DeleteMapping("/users/{id}")
    public ResponseEntity<UserResponse> deleteUser(
            @PathVariable Long id,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "MASTER_ADMIN";
        return ResponseEntity.ok(userService.deleteUser(id, actor));
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<List<AuditLog>> getAuditLogs() {
        return ResponseEntity.ok(auditService.getRecentLogs());
    }
}
