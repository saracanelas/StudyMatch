package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.GroupConfigurationRequest;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.service.GroupConfigurationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.Map;

/**
 * The group configuration of a group assignment (issue #115).
 * Errors (400 / 404 / 409) are turned into { "error": message } by {@link ApiErrorHandler}.
 */
@RestController
@RequestMapping("/api/assignments/{idAssignment}/group-configuration")
public class GroupConfigurationController {

    private final GroupConfigurationService groupConfigurationService;

    /**
     * Receives the service that holds the group configuration logic.
     */
    public GroupConfigurationController(GroupConfigurationService groupConfigurationService) {
        this.groupConfigurationService = groupConfigurationService;
    }

    /**
     * GET /api/assignments/{idAssignment}/group-configuration - returns the configuration of the assignment, or 404.
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or @access.teachesAssignment(#idAssignment)")
    public GroupConfiguration getConfiguration(@PathVariable Long idAssignment) {
        return groupConfigurationService.getConfiguration(idAssignment);
    }

    /**
     * POST /api/assignments/{idAssignment}/group-configuration - creates the final configuration and notifies
     * the students of the unit in the assignment's year, or returns 400 / 404 / 409 (409 also when archived).
     * Only the teacher of the unit: the administrator consults and deletes, but does not create (issue #94).
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@access.teachesAssignment(#idAssignment)")
    public GroupConfiguration createConfiguration(@PathVariable Long idAssignment,
                                                  @Valid @RequestBody GroupConfigurationRequest request) {
        return groupConfigurationService.createConfiguration(idAssignment, request);
    }

    /**
     * GET /api/assignments/{idAssignment}/group-configuration/preference-count - how many students already submitted their
     * role preferences, shown before deleting the configuration: { "count": n }, or 404.
     */
    @GetMapping("/preference-count")
    @PreAuthorize("hasRole('ADMIN') or @access.teachesAssignment(#idAssignment)")
    public Map<String, Long> countPreferences(@PathVariable Long idAssignment) {
        return Map.of("count", groupConfigurationService.countPreferences(idAssignment));
    }

    /**
     * DELETE /api/assignments/{idAssignment}/group-configuration - the administrator or the teacher of the unit (issue #104):
     * deletes the configuration, every student answer and the saved groups, so the teacher can create a new one,
     * and notifies the students. Returns 204, 404, or 409 if the assignment is archived.
     * There is no PUT: a configuration is final once submitted.
     */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN') or @access.teachesAssignment(#idAssignment)")
    public void deleteConfiguration(@PathVariable Long idAssignment) {
        groupConfigurationService.deleteConfiguration(idAssignment);
    }
}
