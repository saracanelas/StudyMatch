package com.studymatch.studymatch.dto;

import com.studymatch.studymatch.model.GroupFormationMode;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Data sent by the teacher to create or update a group configuration.
 * {@code mode} is optional: without it the configuration uses roles. In cold start mode only the
 * number of students is sent, without roles.
 */
public record GroupConfigurationRequest(
        @NotNull(message = "O número de alunos é obrigatório")
        @Min(value = MIN_STUDENTS, message = "Cada grupo tem de ter pelo menos " + MIN_STUDENTS + " alunos")
        @Max(value = MAX_STUDENTS, message = "Cada grupo pode ter no máximo " + MAX_STUDENTS + " alunos")
        Integer numberOfStudents,

        List<@NotBlank(message = "Todas as roles têm de ser preenchidas")
             @Size(max = 50, message = "Cada role pode ter no máximo 50 caracteres") String> roles,

        GroupFormationMode mode
) {
    public static final int MIN_STUDENTS = 2;
    public static final int MAX_STUDENTS = 10;

    /**
     * A configuration with roles (ROLES mode).
     */
    public GroupConfigurationRequest(Integer numberOfStudents, List<String> roles) {
        this(numberOfStudents, roles, null);
    }

    /**
     * The mode chosen by the teacher; ROLES if none was sent.
     */
    public GroupFormationMode modeOrDefault() {
        return mode == null ? GroupFormationMode.ROLES : mode;
    }

    /**
     * With roles, the list of roles is required.
     */
    @AssertTrue(message = "A lista de roles é obrigatória")
    public boolean isRolesPresentWhenNeeded() {
        return modeOrDefault() != GroupFormationMode.ROLES || roles != null;
    }

    /**
     * In cold start mode the groups have no roles, so none can be sent.
     */
    @AssertTrue(message = "No modo cold start os grupos não têm roles")
    public boolean isWithoutRolesInColdStart() {
        return modeOrDefault() != GroupFormationMode.COLD_START || roles == null || roles.isEmpty();
    }

    /**
     * Each member of the group needs exactly one role. Only checked with roles and when the number of students
     * is itself valid, so the teacher sees the more basic error first.
     */
    @AssertTrue(message = "O número de roles tem de ser igual ao número de alunos")
    public boolean isRolesMatchingStudents() {
        if (modeOrDefault() != GroupFormationMode.ROLES || numberOfStudents == null || roles == null
                || numberOfStudents < MIN_STUDENTS || numberOfStudents > MAX_STUDENTS) {
            return true;
        }
        return roles.size() == numberOfStudents;
    }

    /**
     * Returns the roles without surrounding spaces; empty if none were sent.
     */
    public List<String> trimmedRoles() {
        return roles == null ? List.of() : roles.stream().map(String::trim).toList();
    }
}
