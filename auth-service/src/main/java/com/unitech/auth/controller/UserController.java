package com.unitech.auth.controller;

import java.time.Instant;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.unitech.auth.dto.ChangePasswordRequest;
import com.unitech.auth.dto.LoginRequest;
import com.unitech.auth.dto.LoginResponse;
import com.unitech.auth.dto.UserResponse;
import com.unitech.auth.entity.Department;
import com.unitech.auth.entity.Role;
import com.unitech.auth.entity.User;
import com.unitech.auth.service.AuditService;
import com.unitech.auth.service.LoginService;
import com.unitech.auth.service.UserService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class UserController {

    private final UserService userService;
    private final LoginService loginService;
    private final AuditService auditService;

    public UserController(
            UserService userService,
            LoginService loginService,
            AuditService auditService) {
        this.userService = userService;
        this.loginService = loginService;
        this.auditService = auditService;
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> registerUser(@Valid @RequestBody User user) {
        user.setRole(Role.USER);
        if (user.getDepartment() == null || user.getDepartment() == Department.ALL) {
            user.setDepartment(Department.PRODUCTION);
        }
        user.setActive(true);
        User savedUser = userService.createUser(user, user.getUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(new UserResponse(savedUser));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> loginUser(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(loginService.login(request));
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> currentUser(Authentication authentication) {
        return ResponseEntity.ok(userService.getUserByUsername(authentication.getName()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "UNKNOWN";
        auditService.record(actor, "LOGOUT", "USER", actor, "User logged out");
        return ResponseEntity.ok(Map.of(
                "message", "Logged out successfully",
                "username", actor,
                "timestamp", Instant.now().toString()
        ));
    }

    @PostMapping("/change-password")
    public ResponseEntity<Map<String, String>> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            Authentication authentication) {
        userService.changePassword(
                authentication.getName(),
                request.getOldPassword(),
                request.getNewPassword());
        return ResponseEntity.ok(Map.of("message", "Password changed successfully"));
    }
}
