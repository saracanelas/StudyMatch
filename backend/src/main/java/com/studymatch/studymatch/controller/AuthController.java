package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.LoginRequest;
import com.studymatch.studymatch.service.AuthService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, String>> login(@Valid @RequestBody LoginRequest credentials,
                                                     BindingResult validation) {
        // With BindingResult, Spring does not throw on invalid fields: this method answers itself,
        // with a login-specific message instead of the generic one from ValidationErrorHandler
        if (validation.hasErrors()) {
            return ResponseEntity.badRequest().body(
                    Map.of("error", "Indique o email e a palavra-passe")
            );
        }

        boolean authenticated = authService.login(credentials.email(), credentials.password());

        if (!authenticated) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Email ou palavra-passe incorretos"));
        }

        return ResponseEntity.ok(
                Map.of("message", "Sessão iniciada com sucesso")
        );
    }
}
