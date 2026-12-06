package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.dto.LoginRequest;
import com.studymatch.studymatch.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    // Stores the authenticated user in the HTTP session (the browser resends the JSESSIONID cookie)
    private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@Valid @RequestBody LoginRequest credentials, BindingResult validation,
        HttpServletRequest request, HttpServletResponse response) {
        // With BindingResult, Spring does not throw on invalid fields: this method answers itself,
        // with a login-specific message instead of the generic one from ValidationErrorHandler
        if (validation.hasErrors()) {
            return error(HttpStatus.BAD_REQUEST, "Indique o email e a palavra-passe");
        }

        Optional<AuthResult> authenticated;
        try {
            authenticated = authService.login(credentials.email(), credentials.password());
        } catch (ResponseStatusException e) {
            // e.g. 403 for a deactivated teacher: no session is created
            return error(HttpStatus.valueOf(e.getStatusCode().value()), e.getReason());
        }

        if (authenticated.isEmpty()) {
            return error(HttpStatus.UNAUTHORIZED, "Email ou palavra-passe incorretos");
        }

        AuthResult user = authenticated.get();
        startSession(user, request, response);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "Sessão iniciada com sucesso");
        body.put("role", user.role().name());
        body.put("id", user.id());
        body.put("name", user.name());
        body.put("email", user.email());
        if (user.studentNumber() != null) {
            body.put("studentNumber", user.studentNumber());
        }
        return ResponseEntity.ok(body);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);

        if (session != null) {
            session.invalidate();
        }

        SecurityContextHolder.clearContext();
        return ResponseEntity.noContent().build();
    }

    private void startSession(AuthResult user, HttpServletRequest request, HttpServletResponse response) {
        // New session ID after login (protects against session fixation)
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }

        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_" + user.role().name())));

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);

        securityContextRepository.saveContext(context, request, response);
    }

    private ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", message);
        return ResponseEntity.status(status).body(body);
    }
}