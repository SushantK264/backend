package com.unitech.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.unitech.auth.dto.LoginRequest;
import com.unitech.auth.dto.LoginResponse;
import com.unitech.auth.entity.Department;
import com.unitech.auth.entity.Role;
import com.unitech.auth.entity.User;
import com.unitech.auth.exception.ApiException;
import com.unitech.auth.repository.UserRepository;
import com.unitech.auth.service.AuditService;
import com.unitech.auth.service.JwtService;
import com.unitech.auth.service.LoginService;

class AuthUnitTests {

    private static final String SECRET = "oD5kYh+NGg8R8R9MkDOt6LqY9+24el1AroIlIluVdt0=";

    @Test
    void jwtServiceGeneratesAndValidatesRoleClaim() {
        JwtService jwtService = new JwtService(SECRET, "unitech-auth-service", 3600000L);
        User user = new User();
        user.setId(42L);
        user.setUsername("qa1");
        user.setFullName("Quality User");
        user.setRole(Role.USER);
        user.setDepartment(Department.QUALITY);

        String token = jwtService.generateToken(user);
        assertTrue(jwtService.isTokenValid(token));
        assertEquals("qa1", jwtService.extractUsername(token));
        assertEquals("USER", jwtService.extractRole(token));
        assertEquals("QUALITY", jwtService.extractDepartment(token));
    }

    @Test
    void loginServiceRejectsInactiveUserAndAcceptsValidUser() {
        UserRepository repo = mock(UserRepository.class);
        AuditService audit = mock(AuditService.class);
        PasswordEncoder encoder = new BCryptPasswordEncoder();
        JwtService jwtService = new JwtService(SECRET, "unitech-auth-service", 3600000L);
        LoginService loginService = new LoginService(repo, encoder, jwtService, audit);

        User activeUser = new User();
        activeUser.setId(1L);
        activeUser.setUsername("store1");
        activeUser.setFullName("Store Keeper");
        activeUser.setPassword(encoder.encode("Store@12345"));
        activeUser.setRole(Role.USER);
        activeUser.setDepartment(Department.STORE);
        activeUser.setActive(true);

        when(repo.findByUsername("store1")).thenReturn(Optional.of(activeUser));

        LoginRequest okReq = new LoginRequest();
        okReq.setUsername("store1");
        okReq.setPassword("Store@12345");
        LoginResponse resp = loginService.login(okReq);
        assertEquals("USER", resp.getRole());
        assertEquals("STORE", resp.getDepartment());
        assertNotNull(resp.getToken());

        activeUser.setActive(false);
        assertThrows(ApiException.class, () -> loginService.login(okReq));
    }
}
