package com.studymatch.studymatch.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Data the client sends to create (POST) or update (PUT) a course. It has no id, so the client cannot control it.
 * {@code unitIds} is optional and is saved in the same transaction as the code and name:
 * <ul>
 *     <li>on create, the course starts with these curricular units (none when it is null);</li>
 *     <li>on update, the units of the course are replaced by these ones (left as they are when it is null).</li>
 * </ul>
 */
public record CourseRequest(
        @NotBlank @Size(max = 12) String codeCourse,
        @NotBlank @Size(max = 50) String nameCourse,
        List<Long> unitIds
) {

    /**
     * Creates a request with only the code and name, without curricular units.
     */
    public CourseRequest(String codeCourse, String nameCourse) {
        this(codeCourse, nameCourse, null);
    }
}
