package com.studymatch.studymatch.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Data the client sends to edit an administrator (issue #112). Like {@link AdminRequest}, but the password is
 * optional: when it is missing or blank the current one is kept, as with teachers and students.
 */
public record AdminUpdateRequest(
        @NotBlank @Size(max = 100) String nameAdmin,
        @NotBlank @Email @Size(max = 100) String emailAdmin,
        String passwordAdmin
) {

    public AdminUpdateRequest(String nameAdmin, String emailAdmin) {
        this(nameAdmin, emailAdmin, null);
    }

    @Override
    public String toString() {
        return "AdminUpdateRequest[nameAdmin=" + nameAdmin + ", emailAdmin=" + emailAdmin
                + ", passwordAdmin=" + (passwordAdmin == null ? "null" : "***") + "]";
    }
}
