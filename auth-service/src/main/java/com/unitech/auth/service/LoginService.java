package com.unitech.auth.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.unitech.auth.dto.LoginRequest;
import com.unitech.auth.dto.LoginResponse;
import com.unitech.auth.entity.User;
import com.unitech.auth.exception.ApiException;
import com.unitech.auth.repository.UserRepository;

@Service
public class LoginService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditService auditService;

    public LoginService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditService = auditService;
    }

    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByUsername(request.getUsername())
                .orElse(null);

        if (user == null || !user.isActive()
                || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            auditService.record(request.getUsername(), "LOGIN_FAILED", "USER", request.getUsername(),
                    "Invalid username/password or inactive account");
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Invalid username or password");
        }

        if (user.getRole() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "User role is not assigned");
        }

        String dept = user.getDepartment() != null ? user.getDepartment().name()
                : ("ADMIN".equals(user.getRole().name()) ? "ALL" : "PRODUCTION");
        String token = jwtService.generateToken(user);
        auditService.record(user.getUsername(), "LOGIN_SUCCESS", "USER", String.valueOf(user.getId()),
                "User authenticated with role " + user.getRole().name() + ", dept " + dept);

        return new LoginResponse(
                user.getId(),
                token,
                "Bearer",
                user.getUsername(),
                user.getFullName(),
                user.getRole().name(),
                dept,
                jwtService.computeExpiryInstant()
        );
    }
}
