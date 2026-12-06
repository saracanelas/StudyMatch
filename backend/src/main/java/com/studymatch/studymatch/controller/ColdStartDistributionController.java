package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.ColdStartDistributionResponse;
import com.studymatch.studymatch.service.ColdStartDistributionService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Groups of a group assignment formed in cold start mode, from the profiles of the initial quiz.
 * For the teacher and the administrator only: the response shows the profiles, which students must never see.
 * Errors (400 / 404 / 409) are turned into { "error": message } by {@link ApiErrorHandler}.
 */
@RestController
@RequestMapping("/api/assignments/{idAssignment}/cold-start-distribution")
public class ColdStartDistributionController {

    private final ColdStartDistributionService coldStartDistributionService;

    /**
     * Receives the service that forms the groups in cold start mode.
     */
    public ColdStartDistributionController(ColdStartDistributionService coldStartDistributionService) {
        this.coldStartDistributionService = coldStartDistributionService;
    }

    /**
     * GET /api/assignments/{idAssignment}/cold-start-distribution - forms the groups with the current data and returns them
     * (200). Nothing is saved. 404 if the assignment or its configuration does not exist, 409 if the configuration uses
     * roles, 400 if the unit has no students. Only the administrator and the teachers of the unit (403 otherwise).
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or @access.teachesAssignment(#idAssignment)")
    public ColdStartDistributionResponse getDistribution(@PathVariable Long idAssignment) {
        return coldStartDistributionService.getDistribution(idAssignment);
    }
}
