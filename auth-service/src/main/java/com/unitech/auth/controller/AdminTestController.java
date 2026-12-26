package com.unitech.auth.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/admin")
public class AdminTestController {

	@PreAuthorize("hasRole('ADMIN')")
	@GetMapping("/test")
	public String adminTest() {
	    return "ADMIN access successful!";
	}
}