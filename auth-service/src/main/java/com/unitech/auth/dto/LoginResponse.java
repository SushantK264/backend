package com.unitech.auth.dto;

import java.time.Instant;

public class LoginResponse {

    private final Long userId;
    private final String token;
    private final String tokenType;
    private final String username;
    private final String fullName;
    private final String role;
    private final String department;
    private final Instant expiresAt;

    public LoginResponse() {
        this(null, null, null, null, null, null, null, null);
    }

    public LoginResponse(String token, String tokenType, String username, String role) {
        this(null, token, tokenType, username, null, role, "ALL", null);
    }

    public LoginResponse(
            Long userId,
            String token,
            String tokenType,
            String username,
            String fullName,
            String role,
            String department,
            Instant expiresAt) {
        this.userId = userId;
        this.token = token;
        this.tokenType = tokenType;
        this.username = username;
        this.fullName = fullName;
        this.role = role;
        this.department = department;
        this.expiresAt = expiresAt;
    }

    public Long getUserId() { return userId; }
    public String getToken() { return token; }
    public String getTokenType() { return tokenType; }
    public String getUsername() { return username; }
    public String getFullName() { return fullName; }
    public String getRole() { return role; }
    public String getDepartment() { return department; }
    public Instant getExpiresAt() { return expiresAt; }
}
