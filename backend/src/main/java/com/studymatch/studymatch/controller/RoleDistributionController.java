package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.RoleDistributionResponse;
import com.studymatch.studymatch.service.RoleDistributionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Distribution of the students of a curricular unit by role and by group.
 * For the administrator only: the response shows the roles, which students must never see.
 */
@RestController
@RequestMapping("/api/units/{idUnit}/role-distribution")
public class RoleDistributionController {

    private final RoleDistributionService roleDistributionService;

    /**
     * Receives the service that runs the distribution.
     */
    public RoleDistributionController(RoleDistributionService roleDistributionService) {
        this.roleDistributionService = roleDistributionService;
    }

    /**
     * GET /api/units/{idUnit}/role-distribution - calculates the distribution with the current data and
     * returns it (200). Nothing is saved. Returns 404 if the unit or its group configuration does not exist,
     * or 400 if the unit has no students.
     */
    @GetMapping
    public RoleDistributionResponse getDistribution(@PathVariable Long idUnit) {
        return roleDistributionService.getDistribution(idUnit);
    }
}
