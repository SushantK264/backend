package com.unitech.auth.config;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.unitech.auth.entity.Department;
import com.unitech.auth.entity.Role;
import com.unitech.auth.entity.User;
import com.unitech.auth.repository.UserRepository;

@Configuration
public class AuthBootstrapRunner {

    private static final Logger logger = LoggerFactory.getLogger(AuthBootstrapRunner.class);

    private static final List<String> LEGACY_EXTRA_USERNAMES = List.of(
            "sysadmin", "manager", "operator1", "testoperator",
            "testmanager", "mgr1", "op1", "Sagar"
    );

    @Bean
    public CommandLineRunner seedDefaultUsers(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JdbcTemplate jdbcTemplate) {
        return args -> {
            migrateAndTrimAccounts(jdbcTemplate, passwordEncoder);
            ensureUser(userRepository, passwordEncoder, "admin", "admin@unitech.com",
                    "System Admin", "Admin@12345", Role.ADMIN, Department.ALL);
            ensureUser(userRepository, passwordEncoder, "store1", "store1@unitech.com",
                    "Store Department", "Store@12345", Role.USER, Department.STORE);
            ensureUser(userRepository, passwordEncoder, "prod1", "prod1@unitech.com",
                    "Production Department", "Prod@12345", Role.USER, Department.PRODUCTION);
            ensureUser(userRepository, passwordEncoder, "qa1", "qa1@unitech.com",
                    "Quality Department", "Qa@12345", Role.USER, Department.QUALITY);
        };
    }

    private void migrateAndTrimAccounts(JdbcTemplate jdbcTemplate, PasswordEncoder encoder) {
        try {
            jdbcTemplate.execute("ALTER TABLE users MODIFY COLUMN role VARCHAR(30) NOT NULL");
            jdbcTemplate.execute("ALTER TABLE users MODIFY COLUMN department VARCHAR(30) DEFAULT 'PRODUCTION'");
            jdbcTemplate.update("UPDATE users SET department = 'ALL' WHERE role IN ('MASTER_ADMIN', 'ADMIN')");
            jdbcTemplate.update("UPDATE users SET role = 'ADMIN', department = 'ALL' WHERE role = 'MASTER_ADMIN'");
            jdbcTemplate.update("UPDATE users SET role = 'USER' WHERE role IN ('MANAGER', 'OPERATOR', 'STORE', 'QA')");

            // One-time cleanup when legacy multi-seed accounts are still present: reset admin password & remove extras
            Integer legacyCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM users WHERE username IN ('sysadmin','mgr1','op1','operator1','manager','testoperator','testmanager','Sagar')",
                    Integer.class);
            if (legacyCount != null && legacyCount > 0) {
                jdbcTemplate.update(
                        "UPDATE users SET password = ?, full_name = 'System Admin', role = 'ADMIN', department = 'ALL', active = true WHERE username = 'admin'",
                        encoder.encode("Admin@12345"));
                String placeholders = String.join(",", LEGACY_EXTRA_USERNAMES.stream().map(u -> "?").toList());
                jdbcTemplate.update("DELETE FROM users WHERE username IN (" + placeholders + ")",
                        LEGACY_EXTRA_USERNAMES.toArray());
                logger.info("Cleaned {} legacy/demo accounts; retaining 1 Admin + 3 Department users", legacyCount);
            }
        } catch (Exception ex) {
            logger.warn("Legacy user migration note: {}", ex.getMessage());
        }
    }

    private void ensureUser(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            String username,
            String email,
            String fullName,
            String rawPassword,
            Role role,
            Department department) {
        if (userRepository.existsByUsername(username) || userRepository.existsByEmail(email)) {
            return;
        }
        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setFullName(fullName);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        user.setDepartment(department);
        user.setActive(true);
        userRepository.save(user);
        logger.info("Seeded default user '{}' (role={}, dept={})", username, role, department);
    }
}
