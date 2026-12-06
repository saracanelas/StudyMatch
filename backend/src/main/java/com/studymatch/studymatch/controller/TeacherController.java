package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.TeacherRequest;
import com.studymatch.studymatch.dto.TeacherResponse;
import com.studymatch.studymatch.service.TeacherService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import com.studymatch.studymatch.dto.CurricularUnitResponse;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/teachers")
public class TeacherController {

    private final TeacherService teacherService;

    /**
     * Receives the service that holds the teacher logic.
     */
    public TeacherController(TeacherService teacherService) {
        this.teacherService = teacherService;
    }

    /**
     * GET /api/teachers - lists all teachers.
     */
    @GetMapping
    public List<TeacherResponse> getAllTeachers() {
        return teacherService.getAllTeachers();
    }

    /**
     * GET /api/teachers/{id} - returns one teacher, or 404 with an error message.
     */
    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnTeacherId(#id)")
    public ResponseEntity<?> getTeacherById(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(teacherService.getTeacherById(id));
        } catch (ResponseStatusException e) {
            return errorResponse(e);
        }
    }

    /**
     * POST /api/teachers - creates a teacher from its name and e-mail and, when "unitIds" is sent, with the units
     * they teach, all in one transaction. Returns 400 (invalid unit id) / 404 (unit missing) / 409 (e-mail taken)
     * without creating anything.
     */
    @PostMapping
    public ResponseEntity<?> createTeacher(@Valid @RequestBody TeacherRequest newTeacher) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(teacherService.createTeacher(newTeacher));
        } catch (ResponseStatusException e) {
            return errorResponse(e);
        }
    }

    /**
     * PUT /api/teachers/{id} - changes the name and e-mail of a teacher and, when "unitIds" is sent, the units they
     * teach, all in one transaction. Returns 400 (invalid unit id) / 404 (teacher or unit missing) / 409 (e-mail taken,
     * or inactive teacher, who must be activated first) without changing anything.
     */
    @PutMapping("/{id}")
    public ResponseEntity<?> updateTeacher(@PathVariable Long id, @Valid @RequestBody TeacherRequest updatedTeacher) {
        try {
            return ResponseEntity.ok(teacherService.updateTeacher(id, updatedTeacher));
        } catch (ResponseStatusException e) {
            return errorResponse(e);
        }
    }
    /**
     * GET /api/teachers/{id}/units - lists the curricular units taught by a teacher, or 404 with an error message.
     */
    @GetMapping("/{id}/units")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnTeacherId(#id)")
    public ResponseEntity<?> getTeacherUnits(@PathVariable Long id) {
        try {
            List<CurricularUnitResponse> units = teacherService.getTeacherUnits(id);
            return ResponseEntity.ok(units);
        } catch (ResponseStatusException e) {
            return errorResponse(e);
        }
    }
    /**
     * PUT /api/teachers/{id}/units - sets the curricular units of a teacher from a list of unit ids, e.g. [1, 2].
     * Units missing from the list are removed from the teacher. Returns 404 if the teacher or a unit does not exist,
     * and 409 if the teacher is inactive.
     */
    @PutMapping("/{id}/units")
    public ResponseEntity<?> setTeacherUnits(@PathVariable Long id, @RequestBody List<Long> unitIds) {
        try {
            return ResponseEntity.ok(teacherService.setTeacherUnits(id, unitIds));
        } catch (ResponseStatusException e) {
            return errorResponse(e);
        }
    }
    /**
     * PATCH /api/teachers/{id}/deactivate - administrator: deactivates a teacher, who can no longer log in or use
     * the system. The teacher loses all their units, which must be associated with another teacher, and cannot be
     * edited while inactive. Returns the updated teacher, or 404.
     */
    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<?> deactivateTeacher(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(teacherService.setActive(id, false));
        } catch (ResponseStatusException e) {
            return errorResponse(e);
        }
    }

    /**
     * PATCH /api/teachers/{id}/activate - administrator: activates a teacher again, who can log in again, but
     * with no units (the ones they had are not given back). Returns the updated teacher, or 404.
     */
    @PatchMapping("/{id}/activate")
    public ResponseEntity<?> activateTeacher(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(teacherService.setActive(id, true));
        } catch (ResponseStatusException e) {
            return errorResponse(e);
        }
    }

    /**
     * Turns an error thrown by the service into a response with its status code and { "error": message }.
     */
    private ResponseEntity<Map<String, String>> errorResponse(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("error", e.getReason()));
    }
}