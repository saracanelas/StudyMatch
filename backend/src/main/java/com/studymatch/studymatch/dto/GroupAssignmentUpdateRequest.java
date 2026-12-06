package com.studymatch.studymatch.dto;

import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.GroupAssignment;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Changes the teacher can make to a group assignment (issue #115): a new {@code name}, and/or
 * {@code status = ARCHIVED} to archive it. Both are optional, but at least one must be sent. An archived
 * assignment cannot be opened again.
 */
public record GroupAssignmentUpdateRequest(
        // At least one character that is not a space. "\s*+" is possessive and "\s"/"\S" never overlap, so the
        // check is linear (".*\S.*" backtracks and Sonar flags it, rule java:S8786)
        @Pattern(regexp = "(?s)\\s*+\\S.*", message = "O nome do trabalho não pode ficar vazio")
        @Size(max = GroupAssignment.MAX_NAME_LENGTH,
                message = "O nome do trabalho pode ter no máximo " + GroupAssignment.MAX_NAME_LENGTH + " caracteres")
        String name,
        AssignmentStatus status
) {}
