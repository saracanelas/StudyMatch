package com.studymatch.studymatch.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;

public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_BYTES = 72;

    private PasswordPolicy() {}

    public static boolean isProvided(String password) {
        return password != null && !password.isBlank();
    }

    public static String validated(String password) {
        if (!isProvided(password)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A palavra-passe é obrigatória");
        }
        if (password.length() < MIN_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A palavra-passe tem de ter pelo menos " + MIN_LENGTH + " caracteres");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A palavra-passe é demasiado longa!");
        }
        return password;
    }
}