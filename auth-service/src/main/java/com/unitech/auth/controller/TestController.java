package com.unitech.auth.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/test")
public class TestController {

    @GetMapping
    public String test() {
        return "JWT Authentication Successful!";
    }

    @GetMapping("/admin")
    @PreAuthorize("hasRole('MASTER_ADMIN')")
    public String adminTest() {
        return "Welcome MASTER_ADMIN!";
    }

    @GetMapping("/manager")
    @PreAuthorize("hasRole('MANAGER')")
    public String managerTest() {
        return "Welcome MANAGER!";
    }

    @GetMapping("/operator")
    @PreAuthorize("hasRole('OPERATOR')")
    public String operatorTest() {
        return "Welcome OPERATOR!";
    }
}
