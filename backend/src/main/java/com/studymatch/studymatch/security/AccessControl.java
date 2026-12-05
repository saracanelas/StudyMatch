
package com.studymatch.studymatch.security;

import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.model.UserRole;
import com.studymatch.studymatch.repository.TeacherRepository;
import com.studymatch.studymatch.service.EnrollmentService;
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

    public AccessControl(TeacherRepository teacherRepository, EnrollmentService enrollmentService) {
        this.teacherRepository = teacherRepository;
        this.enrollmentService = enrollmentService;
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

    /** The authenticated student is actively enrolled in this course unit. */
    public boolean isEnrolledInUnit(Long idUnit) {
        AuthResult user = currentUser();
        return user != null && user.role() == UserRole.STUDENT && user.studentNumber() != null
                && enrollmentService.isEnrolled(idUnit, user.studentNumber());
    }

    private AuthResult currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof AuthResult user ? user : null;
    }
}
