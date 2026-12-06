package com.studymatch.studymatch.dto;
import com.studymatch.studymatch.model.UserRole;
import java.io.Serializable;

/**
 * Implements {@code Serializable} to allow {@code AuthResult} objects to be serialized,
 * enabling them to be stored, transferred, or replicated when required, such as in HTTP sessions.
 */
public record AuthResult(UserRole role, Long id, String name, String email, String studentNumber) implements Serializable {

    public AuthResult(UserRole role, Long id, String name, String email) {
        this(role, id, name, email, null);
    }
}