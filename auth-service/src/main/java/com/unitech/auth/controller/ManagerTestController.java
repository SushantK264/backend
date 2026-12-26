package com.unitech.auth.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/manager")
public class ManagerTestController {

    @GetMapping("/test")
    public String managerTest() {
        return "MANAGER access successful!";
    }
}