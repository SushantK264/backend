package com.unitech.auth.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.unitech.auth.dto.UpdateUserRequest;
import com.unitech.auth.dto.UserResponse;
import com.unitech.auth.entity.Department;
import com.unitech.auth.entity.Role;
import com.unitech.auth.entity.User;
import com.unitech.auth.exception.ApiException;
import com.unitech.auth.repository.UserRepository;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @Transactional
    public User createUser(User user, String actorUsername) {
        if (userRepository.existsByUsername(user.getUsername())) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Username already exists");
        }
        if (userRepository.existsByEmail(user.getEmail())) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Email already exists");
        }
        if (user.getRole() == null) {
            user.setRole(Role.USER);
        }
        if (user.getRole() == Role.ADMIN) {
            user.setDepartment(Department.ALL);
        } else if (user.getDepartment() == null || user.getDepartment() == Department.ALL) {
            user.setDepartment(Department.PRODUCTION);
        }
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        User saved = userRepository.save(user);
        auditService.record(actorUsername, "USER_CREATED", "USER", String.valueOf(saved.getId()),
                "Created user " + saved.getUsername() + " (role=" + saved.getRole()
                        + ", dept=" + saved.getDepartment() + ")");
        return saved;
    }

    public User createUser(User user) {
        return createUser(user, "SYSTEM");
    }

    @Transactional(readOnly = true)
    public List<UserResponse> getAllUsers() {
        return userRepository.findAll()
                .stream()
                .map(UserResponse::new)
                .toList();
    }

    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "User not found"));
        return new UserResponse(user);
    }

    @Transactional(readOnly = true)
    public UserResponse getUserByUsername(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "User not found"));
        return new UserResponse(user);
    }

    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request, String actorUsername) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "User not found"));

        if (!user.getEmail().equalsIgnoreCase(request.getEmail())
                && userRepository.existsByEmail(request.getEmail())) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Email already exists");
        }

        user.setFullName(request.getFullName());
        user.setEmail(request.getEmail());
        if (request.getRole() != null) {
            user.setRole(request.getRole());
        }
        if (user.getRole() == Role.ADMIN) {
            user.setDepartment(Department.ALL);
        } else if (request.getDepartment() != null && request.getDepartment() != Department.ALL) {
            user.setDepartment(request.getDepartment());
        } else if (user.getDepartment() == null || user.getDepartment() == Department.ALL) {
            user.setDepartment(Department.PRODUCTION);
        }
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            user.setPassword(passwordEncoder.encode(request.getPassword()));
        }

        User updatedUser = userRepository.save(user);
        auditService.record(actorUsername, "USER_UPDATED", "USER", String.valueOf(updatedUser.getId()),
                "Updated user " + updatedUser.getUsername() + " (role=" + updatedUser.getRole()
                        + ", dept=" + updatedUser.getDepartment() + ")");
        return new UserResponse(updatedUser);
    }

    @Transactional
    public void changePassword(String username, String oldPassword, String newPassword) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "User not found"));

        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Old password is incorrect");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        auditService.record(username, "PASSWORD_CHANGED", "USER", String.valueOf(user.getId()),
                "Password changed by user");
    }

    @Transactional
    public UserResponse updateUserStatus(Long id, boolean active, String actorUsername) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "User not found"));

        user.setActive(active);
        User updatedUser = userRepository.save(user);
        auditService.record(actorUsername, "USER_STATUS_CHANGED", "USER", String.valueOf(updatedUser.getId()),
                "Set active=" + active + " for " + updatedUser.getUsername());
        return new UserResponse(updatedUser);
    }

    @Transactional
    public UserResponse deleteUser(Long id, String actorUsername) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "User not found"));

        if ("admin".equalsIgnoreCase(user.getUsername())) {
            throw new ApiException(HttpStatus.CONFLICT, "CANNOT_DELETE_ADMIN",
                    "Primary system admin account cannot be deleted.");
        }
        if (actorUsername != null && actorUsername.equalsIgnoreCase(user.getUsername())) {
            throw new ApiException(HttpStatus.CONFLICT, "CANNOT_DELETE_SELF",
                    "You cannot delete your own currently logged-in account.");
        }

        UserResponse snapshot = new UserResponse(user);
        userRepository.delete(user);
        auditService.record(actorUsername, "USER_DELETED", "USER", String.valueOf(id),
                "Deleted user " + snapshot.getUsername());
        return snapshot;
    }
}
