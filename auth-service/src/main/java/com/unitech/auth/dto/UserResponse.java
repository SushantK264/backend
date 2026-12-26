
package com.unitech.auth.dto;

import java.time.LocalDateTime;

import com.unitech.auth.entity.Department;
import com.unitech.auth.entity.Role;
import com.unitech.auth.entity.User;

public class UserResponse {

    private Long id;
    private String username;
    private String email;
    private String fullName;
    private Role role;
    private Department department;
    private boolean active;
    private LocalDateTime createdAt;

    public UserResponse(User user) {

        if (user == null) {
            throw new IllegalArgumentException("User cannot be null");
        }

        this.id = user.getId();
        this.username = user.getUsername();
        this.email = user.getEmail();
        this.fullName = user.getFullName();
        this.role = user.getRole();
        this.department = user.getDepartment();
        this.active = user.isActive();
        this.createdAt = user.getCreatedAt();
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public String getFullName() {
        return fullName;
    }

    public Role getRole() {
        return role;
    }

    public Department getDepartment() {
        return department;
    }

    public boolean isActive() {
        return active;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
