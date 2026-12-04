package com.studymatch.studymatch.dto;
import com.studymatch.studymatch.model.UserRole;


public record AuthResult(UserRole role, Long id, String name, String email, String studentNumber) {

    public AuthResult(UserRole role, Long id, String name, String email) {
        this(role, id, name, email, null);
    }
}