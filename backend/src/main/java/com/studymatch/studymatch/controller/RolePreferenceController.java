package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.RolePreferenceRequest;
import com.studymatch.studymatch.model.RolePreference;
import com.studymatch.studymatch.service.RolePreferenceService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;

/**
 * Role preferences of the students for a group assignment (issue #115).
 * Errors (400 / 404) are turned into { "error": message } by {@link ApiErrorHandler}.
 */
@RestController
@RequestMapping("/api/assignments/{idAssignment}")
public class RolePreferenceController {

    private final RolePreferenceService rolePreferenceService;

    /**
     * Receives the service that holds the role preference logic.
     */
    public RolePreferenceController(RolePreferenceService rolePreferenceService) {
        this.rolePreferenceService = rolePreferenceService;
    }

    /**
     * GET /api/assignments/{idAssignment}/roles - lists the roles of the assignment, or 404 if it has no configuration.
     */
    @GetMapping("/roles")
    @PreAuthorize("hasRole('ADMIN') or @access.teachesAssignment(#idAssignment)"
            + " or @access.isEnrolledInAssignment(#idAssignment)")
    public List<String> getAvailableRoles(@PathVariable Long idAssignment) {
        return rolePreferenceService.getAvailableRoles(idAssignment);
    }

    /**
     * GET /api/assignments/{idAssignment}/role-preferences/{studentNumber} - returns the student's ranking, or 404.
     */
    @GetMapping("/role-preferences/{studentNumber}")
    @PreAuthorize("@access.isOwnStudentNumber(#studentNumber)")
    public RolePreference getPreference(@PathVariable Long idAssignment, @PathVariable String studentNumber) {
        return rolePreferenceService.getPreference(idAssignment, studentNumber);
    }

    /**
     * PUT /api/assignments/{idAssignment}/role-preferences/{studentNumber} - submits (201) or updates (200) the
     * ranking; 409 once the groups are formed or the assignment is archived.
     */
    @PutMapping("/role-preferences/{studentNumber}")
    @PreAuthorize("@access.isOwnStudentNumber(#studentNumber)")
    public ResponseEntity<RolePreference> submitPreference(@PathVariable Long idAssignment,
                                                           @PathVariable String studentNumber,
                                                           @Valid @RequestBody RolePreferenceRequest request) {
        RolePreferenceService.SubmitResult result =
                rolePreferenceService.submitPreference(idAssignment, studentNumber, request.trimmedRoles());
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.preference());
    }
}
