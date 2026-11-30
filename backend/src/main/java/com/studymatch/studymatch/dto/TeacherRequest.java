package com.studymatch.studymatch.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Data the client sends to create or update a teacher. It has no id, so the client cannot control it.
 * {@code unitIds} is optional: when it is sent on an update, the curricular units taught by the teacher are
 * replaced in the same transaction as the name and e-mail; when it is null, the units are left as they are.
 */
public record TeacherRequest(
        @NotBlank @Size(max = 100) String nameTeacher,
        @NotBlank @Email @Size(max = 100) String emailTeacher,
        List<Long> unitIds
) {

    /**
     * Creates a request with only the name and e-mail, leaving the curricular units unchanged.
     */
    public TeacherRequest(String nameTeacher, String emailTeacher) {
        this(nameTeacher, emailTeacher, null);
    }
}
