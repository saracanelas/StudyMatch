package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.dto.GroupAssignmentRequest;
import com.studymatch.studymatch.dto.GroupAssignmentResponse;
import com.studymatch.studymatch.dto.GroupAssignmentUpdateRequest;
import com.studymatch.studymatch.model.UserRole;
import com.studymatch.studymatch.service.GroupAssignmentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Group assignments ("trabalhos") of the curricular units (issue #115). Only the teacher of the unit creates,
 * renames and archives them; the administrator consults them, archived ones included.
 * Errors (400 / 404 / 409) are turned into { "error": message } by {@link ApiErrorHandler}.
 */
@RestController
@RequestMapping("/api")
public class GroupAssignmentController {

    private final GroupAssignmentService assignmentService;

    /**
     * Receives the service that holds the assignment logic.
     */
    public GroupAssignmentController(GroupAssignmentService assignmentService) {
        this.assignmentService = assignmentService;
    }

    /**
     * GET /api/units/{idUnit}/assignments - the assignments of the unit, newest academic year first; the archived
     * ones only with ?includeArchived=true. 404 if the unit does not exist.
     */
    @GetMapping("/units/{idUnit}/assignments")
    @PreAuthorize("hasRole('ADMIN') or @access.teachesUnit(#idUnit)")
    public List<GroupAssignmentResponse> getAssignments(@PathVariable Long idUnit,
                                                        @RequestParam(defaultValue = "false") boolean includeArchived) {
        return assignmentService.getAssignments(idUnit, includeArchived);
    }

    /**
     * POST /api/units/{idUnit}/assignments - the teacher of the unit creates an assignment in the current academic
     * year (201). 400 without a name, 409 if the unit already has one with that name this year.
     */
    @PostMapping("/units/{idUnit}/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@access.teachesUnit(#idUnit)")
    public GroupAssignmentResponse createAssignment(@PathVariable Long idUnit,
                                                    @Valid @RequestBody GroupAssignmentRequest request,
                                                    Authentication authentication) {
        return assignmentService.createAssignment(idUnit, request, currentTeacherId(authentication));
    }

    /**
     * GET /api/assignments/{idAssignment} - one assignment, for the administrator, the teacher of the unit and the
     * students of the unit in the assignment's year. 404 if it does not exist.
     */
    @GetMapping("/assignments/{idAssignment}")
    @PreAuthorize("hasRole('ADMIN') or @access.teachesAssignment(#idAssignment)"
            + " or @access.isEnrolledInAssignment(#idAssignment)")
    public GroupAssignmentResponse getAssignment(@PathVariable Long idAssignment) {
        return assignmentService.getAssignment(idAssignment);
    }

    /**
     * PATCH /api/assignments/{idAssignment} - the teacher of the unit renames it ({ "name": ... }) and/or archives
     * it ({ "status": "ARCHIVED" }). 400 / 404 / 409 (archived, or name taken).
     */
    @PatchMapping("/assignments/{idAssignment}")
    @PreAuthorize("@access.teachesAssignment(#idAssignment)")
    public GroupAssignmentResponse updateAssignment(@PathVariable Long idAssignment,
                                                    @Valid @RequestBody GroupAssignmentUpdateRequest request) {
        return assignmentService.updateAssignment(idAssignment, request);
    }

    /** The id of the logged-in teacher, taken from the session (never from the request), or null. */
    private static Long currentTeacherId(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof AuthResult user
                && user.role() == UserRole.TEACHER ? user.id() : null;
    }
}
