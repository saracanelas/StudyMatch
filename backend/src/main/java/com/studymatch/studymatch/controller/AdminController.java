package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.AdminRequest;
import com.studymatch.studymatch.dto.AdminResponse;
import com.studymatch.studymatch.dto.AdminUpdateRequest;
import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.model.UserRole;
import com.studymatch.studymatch.service.AdminService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/**
 * Administrators: only an administrator can list, create, edit and delete them (rule on /api/admin/** in
 * SecurityConfig). Errors always come as { "error": message }, so the forms show the Portuguese message.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;
    // The session keeps the logged-in user (AuthResult): it is saved again when an admin edits their own data
    private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();

    /**
     * Receives the service that manages administrators.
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
            return errorResponse(e);
        }
    }

    /**
     * GET /api/admin - every administrator, without the passwords.
     */
    @GetMapping
    public List<AdminResponse> getAllAdmins() {
        return adminService.getAllAdmins();
    }

    /**
     * PUT /api/admin/{id} - changes the name, the e-mail and, when "passwordAdmin" is not blank, the password of an
     * administrator. Returns 400 (short password), 404 (no such administrator) or 409 (e-mail used by any account)
     * without changing anything. When the administrators edit their own data, the session gets the new name and
     * e-mail too, so they do not have to log in again.
     */
    @PutMapping("/{id}")
    public ResponseEntity<?> updateAdmin(@PathVariable Long id, @Valid @RequestBody AdminUpdateRequest admin,
                                         Authentication authentication, HttpServletRequest request,
                                         HttpServletResponse response) {
        try {
            AdminResponse updated = adminService.updateAdmin(id, admin);
            if (id.equals(currentAdminId(authentication))) {
                refreshSession(authentication, updated, request, response);
            }
            return ResponseEntity.ok(updated);
        } catch (ResponseStatusException e) {
            return errorResponse(e);
        }
    }

    /**
     * DELETE /api/admin/{id} - deletes an administrator (204), who can no longer log in. Returns 404 if they do not
     * exist and 409 for the administrator's own account or for the last administrator.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteAdmin(@PathVariable Long id, Authentication authentication) {
        try {
            adminService.deleteAdmin(id, currentAdminId(authentication));
            return ResponseEntity.noContent().build();
        } catch (ResponseStatusException e) {
            return errorResponse(e);
        }
    }

    /** The id of the logged-in administrator, taken from the session (never from the request), or null. */
    private static Long currentAdminId(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof AuthResult user
                && user.role() == UserRole.ADMIN ? user.id() : null;
    }

    /** Saves in the session the logged-in administrator with the new name and e-mail, keeping the same roles. */
    private void refreshSession(Authentication authentication, AdminResponse updated,
                                HttpServletRequest request, HttpServletResponse response) {
        AuthResult user = new AuthResult(UserRole.ADMIN, updated.idAdmin(), updated.nameAdmin(), updated.emailAdmin());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                user, null, authentication.getAuthorities()));
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }

    /** Turns an error thrown by the service into a response with its status code and { "error": message }. */
    private static ResponseEntity<Map<String, String>> errorResponse(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("error", e.getReason()));
    }
}
