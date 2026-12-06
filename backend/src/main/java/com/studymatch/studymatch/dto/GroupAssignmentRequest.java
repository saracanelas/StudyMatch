package com.studymatch.studymatch.dto;

import com.studymatch.studymatch.model.GroupAssignment;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Data the teacher sends to create a group assignment (issue #115). The unit comes from the URL and the academic
 * year is always the current one.
 */
public record GroupAssignmentRequest(
        @NotBlank(message = "O nome do trabalho é obrigatório")
        @Size(max = GroupAssignment.MAX_NAME_LENGTH,
                message = "O nome do trabalho pode ter no máximo " + GroupAssignment.MAX_NAME_LENGTH + " caracteres")
        String name
) {}
