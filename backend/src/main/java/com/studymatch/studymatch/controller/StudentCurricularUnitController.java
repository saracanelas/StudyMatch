package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.StudentCurricularUnitRequest;
import com.studymatch.studymatch.dto.GradeImportRequest;
import com.studymatch.studymatch.dto.GradeRequest;
import com.studymatch.studymatch.model.StudentCurricularUnit;
import com.studymatch.studymatch.service.InvalidGradeImportException;
import com.studymatch.studymatch.service.StudentCurricularUnitService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.access.prepost.PreAuthorize;
import com.studymatch.studymatch.dto.UnitEnrollmentResponse;

import java.util.List;
import java.util.Map;

/**
 * Enrollments of students in curricular units (Student_CU) and their grades.
 */
@RestController
@RequestMapping("/api")
public class StudentCurricularUnitController {

    private final StudentCurricularUnitService studentCurricularUnitService;

    /**
     * Receives the service that holds the enrollment logic.
     */
    public StudentCurricularUnitController(StudentCurricularUnitService studentCurricularUnitService) {
        this.studentCurricularUnitService = studentCurricularUnitService;
    }

    /**
     * GET /api/enrollments - lists every enrollment of the active students with its student, unit and grade.
     */
    @GetMapping("/enrollments")
    public List<StudentCurricularUnit> getAllEnrollments() {
        return studentCurricularUnitService.getAllEnrollments();
    }

    /**
     * GET /api/units/{id}/enrollments - lists the active students enrolled in a curricular unit, with their grades.
     */
    @GetMapping("/units/{id}/enrollments")
    @PreAuthorize("hasRole('ADMIN') or @access.teachesUnit(#id)")
    public ResponseEntity<?> getEnrollmentsOfUnit(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(studentCurricularUnitService.getEnrollmentsOfUnit(id).stream()
                    .map(UnitEnrollmentResponse::from)
                    .toList());
        } catch (ResponseStatusException e) {
            return errorResponse(e);
        }
    }

    /**
     * GET /api/students/{id}/enrollments - lists the curricular units a student is enrolled in, with the grades
     * (empty while the student is inactive).
     */
    @GetMapping("/students/{id}/enrollments")
    public ResponseEntity<?> getEnrollmentsOfStudent(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(studentCurricularUnitService.getEnrollmentsOfStudent(id));
        } catch (ResponseStatusException e) {
            return errorResponse(e);
        }
    }

    /**
     * GET /api/students/{studentNumber}/grades - "Minhas UCs": the units the logged-in student is enrolled in,
     * with their grades. Read only, and a student can only see their own (checked with @PreAuthorize).
     */
    @GetMapping("/students/{studentNumber}/grades")
    @PreAuthorize("@access.isOwnStudentNumber(#studentNumber)")
    public ResponseEntity<?> getGradesOfStudent(@PathVariable String studentNumber) {
        try {
            return ResponseEntity.ok(studentCurricularUnitService.getGradesOfStudentNumber(studentNumber));
        } catch (ResponseStatusException e) {
            return errorResponse(e);
        }
    }

    /**
     * POST /api/enrollments - enrolls a student in a curricular unit, e.g. { "studentId": 1, "unitId": 2 }.
     * Returns 404 if the student or unit does not exist and 409 if the student is already enrolled.
     */
    @PostMapping("/enrollments")
    public ResponseEntity<?> enroll(@RequestBody StudentCurricularUnitRequest request) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(studentCurricularUnitService.enroll(request.studentId(), request.unitId()));
        } catch (ResponseStatusException e) {
            return errorResponse(e);
        }
    }

    /**
     * PUT /api/enrollments/{id}/grade - registers or updates the grade, e.g. { "grade": 15.5 } ({ "grade": null } clears it).
     * Returns 400 if the grade is not between 0 and 20, 404 if the enrollment does not exist and 409 if the student
     * was deactivated.
     */
    @PutMapping("/enrollments/{id}/grade")
    @PreAuthorize("hasRole('TEACHER') and @access.teachesUnitOfEnrollment(#id)")
    public ResponseEntity<?> setGrade(@PathVariable Long id, @RequestBody GradeRequest request) {
        try {
            return ResponseEntity.ok(UnitEnrollmentResponse.from(
                    studentCurricularUnitService.setGrade(id, request.grade())));
        } catch (ResponseStatusException e) {
            return errorResponse(e);
        }
    }

    /**
     * POST /api/units/{id}/grades/import - registers the grades of the teacher's CSV file in the unit, for the
     * enrollments of the current academic year, e.g. { "grades": [{ "line": 2, "numberStudent": "2024001",
     * "grade": 15.5 }] }. Only the teacher of the unit. All or nothing: 200 with { "imported": n }, or 400 with
     * { "error", "errors": [{ "line", "message" }] } listing every invalid line, and then no grade changes.
     */
    @PostMapping("/units/{id}/grades/import")
    @PreAuthorize("@access.teachesUnit(#id)")
    public ResponseEntity<?> importGrades(@PathVariable Long id, @RequestBody GradeImportRequest request) {
        try {
            return ResponseEntity.ok(Map.of("imported", studentCurricularUnitService.importGrades(id, request)));
        } catch (InvalidGradeImportException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage(), "errors", e.getErrors()));
        } catch (ResponseStatusException e) {
            return errorResponse(e);
        }
    }

    /**
     * DELETE /api/enrollments/{id} - removes an enrollment (and its grade); 409 if the student is inactive.
     */
    @DeleteMapping("/enrollments/{id}")
    public ResponseEntity<?> unenroll(@PathVariable Long id) {
        try {
            studentCurricularUnitService.unenroll(id);
            return ResponseEntity.noContent().build();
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
