package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.SavedGroupsResponse;
import com.studymatch.studymatch.dto.StudentGroupResponse;
import com.studymatch.studymatch.service.GroupService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * The groups saved for a group assignment (issues #55, #115).
 * The endpoints on /groups are for the teacher and the administrator only, because they show the roles;
 * a student uses /groups/students/{studentNumber}, whose response never has roles.
 * Errors (400 / 403 / 404 / 409) are turned into { "error": message } by {@link ApiErrorHandler}.
 */
@RestController
@RequestMapping("/api/assignments/{idAssignment}/groups")
public class GroupController {

    private final GroupService groupService;

    /**
     * Receives the service that saves and reads the groups.
     */
    public GroupController(GroupService groupService) {
        this.groupService = groupService;
    }

    /**
     * GET /api/assignments/{idAssignment}/groups - the saved groups with the members and their roles (200; an empty list
     * of groups if they were not saved yet), or 404 if the assignment does not exist.
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or @access.teachesAssignment(#idAssignment)")
    public SavedGroupsResponse getGroups(@PathVariable Long idAssignment) {
        return groupService.getGroups(idAssignment);
    }

    /**
     * POST /api/assignments/{idAssignment}/groups - forms the groups with the current data and saves them (201).
     * 409 if they were already saved or the assignment is archived, 404 without assignment or configuration,
     * 400 if the unit has no students in the assignment's year.
     * Only the teacher of the unit: the administrator consults and deletes, but does not form groups (issue #94).
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@access.teachesAssignment(#idAssignment)")
    public SavedGroupsResponse saveGroups(@PathVariable Long idAssignment) {
        return groupService.saveGroups(idAssignment);
    }

    /**
     * DELETE /api/assignments/{idAssignment}/groups - the administrator or the teacher of the unit (issue #104): deletes the
     * saved groups and notifies the students (204), 404 if there are none, 409 if the assignment is archived. The configuration and the
     * preferences stay, so the groups can be formed again.
     */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN') or @access.teachesAssignment(#idAssignment)")
    public void deleteGroups(@PathVariable Long idAssignment) {
        groupService.deleteGroups(idAssignment);
    }

    /**
     * GET /api/assignments/{idAssignment}/groups/students/{studentNumber} - the student's group and colleagues, without
     * roles (200). 404 if the groups were not formed yet or the student is in none, 403 if not in the unit.
     */
    @GetMapping("/students/{studentNumber}")
    @PreAuthorize("@access.isOwnStudentNumber(#studentNumber)")
    public StudentGroupResponse getStudentGroup(@PathVariable Long idAssignment, @PathVariable String studentNumber) {
        return groupService.getStudentGroup(idAssignment, studentNumber);
    }
}
