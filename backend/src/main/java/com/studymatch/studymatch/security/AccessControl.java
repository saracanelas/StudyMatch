
package com.studymatch.studymatch.security;

import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.UserRole;
import com.studymatch.studymatch.repository.GroupAssignmentRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import com.studymatch.studymatch.service.EnrollmentService;
import com.studymatch.studymatch.model.StudentCurricularUnit;
import com.studymatch.studymatch.repository.StudentCurricularUnitRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Ownership checks used in @PreAuthorize annotations, for example
 * {@code @PreAuthorize("@access.isOwnStudentNumber(#studentNumber)")}.
 * The identity always comes from the session, never from the request.
 */
@Component("access")
public class AccessControl {

    private final TeacherRepository teacherRepository;
    private final EnrollmentService enrollmentService;
    private final StudentCurricularUnitRepository enrollmentRepository;
    private final GroupAssignmentRepository assignmentRepository;

    public AccessControl(TeacherRepository teacherRepository, EnrollmentService enrollmentService,
        StudentCurricularUnitRepository enrollmentRepository, GroupAssignmentRepository assignmentRepository) {
        this.teacherRepository = teacherRepository;
        this.enrollmentService = enrollmentService;
        this.enrollmentRepository = enrollmentRepository;
        this.assignmentRepository = assignmentRepository;
    }

    /** The authenticated student owns this student number. */
    public boolean isOwnStudentNumber(String studentNumber) {
        AuthResult user = currentUser();
        return user != null && user.role() == UserRole.STUDENT
                && user.studentNumber() != null && user.studentNumber().equals(studentNumber);
    }

    /** The authenticated teacher is this teacher. */
    public boolean isOwnTeacherId(Long idTeacher) {
        AuthResult user = currentUser();
        return user != null && user.role() == UserRole.TEACHER && user.id().equals(idTeacher);
    }

    /** The authenticated teacher teaches this course unit (database check, without trusting the session). */
    public boolean teachesUnit(Long idUnit) {
        AuthResult user = currentUser();
        return user != null && user.role() == UserRole.TEACHER
                && teacherRepository.existsByIdTeacherAndCurricularUnits_IdUnit(user.id(), idUnit);
    }

    /**
     * The authenticated teacher teaches the course unit of this enrollment (Student_CU), so they may grade it.
     * False when the enrollment does not exist.
     */
    public boolean teachesUnitOfEnrollment(Long idEnrollment) {
        AuthResult user = currentUser();
        if (user == null || user.role() != UserRole.TEACHER || idEnrollment == null) {
            return false;
        }
        return enrollmentRepository.findById(idEnrollment)
                .map(StudentCurricularUnit::getCurricularUnit)
                .map(unit -> teacherRepository.existsByIdTeacherAndCurricularUnits_IdUnit(user.id(), unit.getIdUnit()))
                .orElse(false);
    }

    /**
     * The authenticated teacher teaches the course unit of this group assignment (issue #115). False when the
     * assignment does not exist.
     */
    public boolean teachesAssignment(Long idAssignment) {
        AuthResult user = currentUser();
        if (user == null || user.role() != UserRole.TEACHER || idAssignment == null) {
            return false;
        }
        return assignmentRepository.findById(idAssignment)
                .map(assignment -> teacherRepository.existsByIdTeacherAndCurricularUnits_IdUnit(user.id(),
                        assignment.getCurricularUnit().getIdUnit()))
                .orElse(false);
    }

    /**
     * The authenticated student is actively enrolled in the course unit of this group assignment, in the
     * assignment's academic year (issue #115). False when the assignment does not exist.
     */
    public boolean isEnrolledInAssignment(Long idAssignment) {
        AuthResult user = currentUser();
        if (user == null || user.role() != UserRole.STUDENT || user.studentNumber() == null || idAssignment == null) {
            return false;
        }
        return assignmentRepository.findById(idAssignment)
                .map(assignment -> isEnrolled(assignment, user.studentNumber()))
                .orElse(false);
    }

    private boolean isEnrolled(GroupAssignment assignment, String studentNumber) {
        return enrollmentService.isEnrolled(assignment.getCurricularUnit().getIdUnit(), studentNumber,
                assignment.getAcademicYear());
    }

    private AuthResult currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof AuthResult user ? user : null;
    }
}
