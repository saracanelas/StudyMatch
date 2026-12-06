package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.SavedGroupsResponse;
import com.studymatch.studymatch.dto.StudentGroupResponse;
import com.studymatch.studymatch.service.GroupService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * The groups saved for a curricular unit (issue #55).
 * The endpoints on /groups are for the teacher and the administrator only, because they show the roles;
 * a student uses /groups/students/{studentNumber}, whose response never has roles.
 * Errors (400 / 403 / 404 / 409) are turned into { "error": message } by {@link ApiErrorHandler}.
 */
@RestController
@RequestMapping("/api/units/{idUnit}/groups")
public class GroupController {

    private final GroupService groupService;

    /**
     * Receives the service that saves and reads the groups.
     */
    public GroupController(GroupService groupService) {
        this.groupService = groupService;
    }

    /**
     * GET /api/units/{idUnit}/groups - the saved groups with the members and their roles (200; an empty list
     * of groups if they were not saved yet), or 404 if the unit does not exist.
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or @access.teachesUnit(#idUnit)")
    public SavedGroupsResponse getGroups(@PathVariable Long idUnit) {
        return groupService.getGroups(idUnit);
    }

    /**
     * POST /api/units/{idUnit}/groups - forms the groups with the current data and saves them (201).
     * 409 if they were already saved, 404 without unit or configuration, 400 if the unit has no students.
     * Only the teacher of the unit: the administrator consults and deletes, but does not form groups (issue #94).
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@access.teachesUnit(#idUnit)")
    public SavedGroupsResponse saveGroups(@PathVariable Long idUnit) {
        return groupService.saveGroups(idUnit);
    }

    /**
     * DELETE /api/units/{idUnit}/groups - the administrator or the teacher of the unit (issue #104): deletes the
     * saved groups and notifies the students (204), or 404 if there are none. The configuration and the
     * preferences stay, so the groups can be formed again.
     */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN') or @access.teachesUnit(#idUnit)")
    public void deleteGroups(@PathVariable Long idUnit) {
        groupService.deleteGroups(idUnit);
    }

    /**
     * GET /api/units/{idUnit}/groups/students/{studentNumber} - the student's group and colleagues, without
     * roles (200). 404 if the groups were not formed yet or the student is in none, 403 if not in the unit.
     */
    @GetMapping("/students/{studentNumber}")
    @PreAuthorize("@access.isOwnStudentNumber(#studentNumber)")
    public StudentGroupResponse getStudentGroup(@PathVariable Long idUnit, @PathVariable String studentNumber) {
        return groupService.getStudentGroup(idUnit, studentNumber);
    }
}
