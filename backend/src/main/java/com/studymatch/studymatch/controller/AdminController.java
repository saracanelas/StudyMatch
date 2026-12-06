package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.AdminRequest;
import com.studymatch.studymatch.dto.AdminResponse;
import com.studymatch.studymatch.service.AdminService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/**
 * Administrators: only an administrator can list them and create new ones (rule on /api/admin/** in
 * SecurityConfig). Editing and deleting administrators is not done yet.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;

    /**
     * Receives the service that creates and lists administrators.
     */
    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    /**
     * POST /api/admin - creates an administrator (201, without the password in the response). Returns 400 if the
     * password is too short and 409 if the e-mail is used by any account, always with { "error": message }.
     */
    @PostMapping
    public ResponseEntity<?> createAdmin(@Valid @RequestBody AdminRequest admin) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createAdmin(admin));
        } catch (ResponseStatusException e) {
            // Same format as the teacher and student controllers, so the form shows the Portuguese message
            return ResponseEntity.status(e.getStatusCode()).body(Map.of("error", e.getReason()));
        }
    }

    /**
     * GET /api/admin - every administrator, without the passwords.
     */
    @GetMapping
    public List<AdminResponse> getAllAdmins() {
        return adminService.getAllAdmins();
    }
}
