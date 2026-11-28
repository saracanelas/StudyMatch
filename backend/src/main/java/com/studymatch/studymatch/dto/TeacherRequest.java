package com.studymatch.studymatch.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Data the client sends to create or update a teacher. It has no id, so the client cannot control it.
 */
public record TeacherRequest(
        @NotBlank @Size(max = 100) String nameTeacher,
        @NotBlank @Email @Size(max = 100) String emailTeacher
) {}