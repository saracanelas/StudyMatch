package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.GroupConfigurationRequest;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.service.GroupConfigurationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Errors (400 / 404 / 409) are turned into { "error": message } by {@link ApiErrorHandler}.
 */
@RestController
@RequestMapping("/api/units/{idUnit}/group-configuration")
public class GroupConfigurationController {

    private final GroupConfigurationService groupConfigurationService;

    /**
     * Receives the service that holds the group configuration logic.
     */
    public GroupConfigurationController(GroupConfigurationService groupConfigurationService) {
        this.groupConfigurationService = groupConfigurationService;
    }

    /**
     * GET /api/units/{idUnit}/group-configuration - returns the configuration of the unit, or 404.
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or @access.teachesUnit(#idUnit)")
    public GroupConfiguration getConfiguration(@PathVariable Long idUnit) {
        return groupConfigurationService.getConfiguration(idUnit);
    }

    /**
     * POST /api/units/{idUnit}/group-configuration - creates the final configuration and notifies the
     * students of the unit, or returns 400 / 404 / 409.
     * Only the teacher of the unit: the administrator consults and deletes, but does not create (issue #94).
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@access.teachesUnit(#idUnit)")
    public GroupConfiguration createConfiguration(@PathVariable Long idUnit,
                                                  @Valid @RequestBody GroupConfigurationRequest request) {
        return groupConfigurationService.createConfiguration(idUnit, request);
    }

    /**
     * DELETE /api/units/{idUnit}/group-configuration - administrator only: deletes the configuration and
     * every student answer, so the teacher can create a new one. Returns 204, or 404.
     * There is no PUT: a configuration is final once submitted.
     */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteConfiguration(@PathVariable Long idUnit) {
        groupConfigurationService.deleteConfiguration(idUnit);
    }
}
