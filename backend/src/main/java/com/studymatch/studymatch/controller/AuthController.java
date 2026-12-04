package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.dto.LoginRequest;
import com.studymatch.studymatch.service.AuthService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@Valid @RequestBody LoginRequest credentials,
                                                     BindingResult validation) {
        // With BindingResult, Spring does not throw on invalid fields: this method answers itself,
        // with a login-specific message instead of the generic one from ValidationErrorHandler
        if (validation.hasErrors()) {
            return error(HttpStatus.BAD_REQUEST, "Indique o email e a palavra-passe");
        }

        Optional<AuthResult> authenticated = authService.login(credentials.email(), credentials.password());

        if (authenticated.isEmpty()) {
            return error(HttpStatus.UNAUTHORIZED, "Email ou palavra-passe incorretos");
        }

        AuthResult user = authenticated.get();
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

    private ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", message);
        return ResponseEntity.status(status).body(body);
    }
}