package com.studymatch.studymatch.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Data the client sends to create or update a course. It has no id, so the client cannot control it.
 * {@code unitIds} is optional: when it is sent on an update, the curricular units of the course are
 * replaced in the same transaction as the code and name; when it is null, the units are left as they are.
 */
public record CourseRequest(
        @NotBlank @Size(max = 12) String codeCourse,
        @NotBlank @Size(max = 50) String nameCourse,
        List<Long> unitIds
) {

    /**
     * Creates a request with only the code and name, leaving the curricular units unchanged.
     */
    public CourseRequest(String codeCourse, String nameCourse) {
        this(codeCourse, nameCourse, null);
    }
}
