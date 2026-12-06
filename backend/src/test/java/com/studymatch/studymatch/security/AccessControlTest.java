package com.studymatch.studymatch.security;

import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentCurricularUnit;
import com.studymatch.studymatch.model.UserRole;
import com.studymatch.studymatch.repository.TeacherRepository;
import com.studymatch.studymatch.service.EnrollmentService;
import com.studymatch.studymatch.repository.StudentCurricularUnitRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests of the ownership checks, with the user placed directly in the security context.
 */
class AccessControlTest {

    private static final AuthResult ADMIN = new AuthResult(UserRole.ADMIN, 1L, "Admin", "admin@studymatch.pt");
    private static final AuthResult TEACHER = new AuthResult(UserRole.TEACHER, 7L, "Rui", "rui@studymatch.pt");
    private static final AuthResult STUDENT = new AuthResult(UserRole.STUDENT, 20L, "Ana", "ana@studymatch.pt", "20240001");
    private static final AuthResult STUDENT_WITHOUT_NUMBER = new AuthResult(UserRole.STUDENT, 21L, "Rita", "rita@studymatch.pt");

    private TeacherRepository teacherRepository;
    private EnrollmentService enrollmentService;
    private AccessControl access;
    private StudentCurricularUnitRepository enrollmentRepository;

    @BeforeEach
    void setUp() {
        teacherRepository = Mockito.mock(TeacherRepository.class);
        enrollmentService = Mockito.mock(EnrollmentService.class);
        enrollmentRepository = Mockito.mock(StudentCurricularUnitRepository.class);
        access = new AccessControl(teacherRepository, enrollmentService, enrollmentRepository);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private static void logIn(Object principal, String role) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    private static void logIn(AuthResult user) {
        logIn(user, user.role().name());
    }

    // ---------- isOwnStudentNumber ----------

    @Test
    @DisplayName("isOwnStudentNumber is true only for the logged-in student's own number")
    void ownStudentNumber() {
        logIn(STUDENT);

        assertTrue(access.isOwnStudentNumber("20240001"));
        assertFalse(access.isOwnStudentNumber("20240002"));
    }

    @Test
    @DisplayName("isOwnStudentNumber is false without a session, for another role or for a student without number")
    void ownStudentNumberRejected() {
        assertFalse(access.isOwnStudentNumber("20240001"));

        logIn(TEACHER);
        assertFalse(access.isOwnStudentNumber("20240001"));

        logIn(STUDENT_WITHOUT_NUMBER);
        assertFalse(access.isOwnStudentNumber("20240001"));
    }

    @Test
    @DisplayName("A principal that is not an AuthResult (e.g. a plain user name) counts as no user")
    void unknownPrincipal() {
        logIn("20240001", "STUDENT");

        assertFalse(access.isOwnStudentNumber("20240001"));
    }

    // ---------- isOwnTeacherId ----------

    @Test
    @DisplayName("isOwnTeacherId is true only for the logged-in teacher's own id")
    void ownTeacherId() {
        logIn(TEACHER);

        assertTrue(access.isOwnTeacherId(7L));
        assertFalse(access.isOwnTeacherId(8L));
    }

    @Test
    @DisplayName("isOwnTeacherId is false without a session or for another role with the same id")
    void ownTeacherIdRejected() {
        assertFalse(access.isOwnTeacherId(7L));

        logIn(new AuthResult(UserRole.STUDENT, 7L, "Ana", "ana@studymatch.pt", "20240001"));
        assertFalse(access.isOwnTeacherId(7L));
    }

    // ---------- teachesUnit ----------

    @Test
    @DisplayName("teachesUnit asks the database whether the logged-in teacher teaches the unit")
    void teachesUnit() {
        when(teacherRepository.existsByIdTeacherAndCurricularUnits_IdUnit(7L, 3L)).thenReturn(true);
        when(teacherRepository.existsByIdTeacherAndCurricularUnits_IdUnit(7L, 4L)).thenReturn(false);
        logIn(TEACHER);

        assertTrue(access.teachesUnit(3L));
        assertFalse(access.teachesUnit(4L));
    }

    @Test
    @DisplayName("teachesUnit is false without a session or for another role, without asking the database")
    void teachesUnitRejected() {
        assertFalse(access.teachesUnit(3L));

        logIn(ADMIN);
        assertFalse(access.teachesUnit(3L));

        verify(teacherRepository, never()).existsByIdTeacherAndCurricularUnits_IdUnit(any(), any());
    }

    // ---------- isEnrolledInUnit ----------

    @Test
    @DisplayName("isEnrolledInUnit asks whether the logged-in student is actively enrolled in the unit")
    void enrolledInUnit() {
        when(enrollmentService.isEnrolled(3L, "20240001")).thenReturn(true);
        when(enrollmentService.isEnrolled(4L, "20240001")).thenReturn(false);
        logIn(STUDENT);

        assertTrue(access.isEnrolledInUnit(3L));
        assertFalse(access.isEnrolledInUnit(4L));
    }

    @Test
    @DisplayName("isEnrolledInUnit is false without a session, for another role or for a student without number")
    void enrolledInUnitRejected() {
        assertFalse(access.isEnrolledInUnit(3L));

        logIn(TEACHER);
        assertFalse(access.isEnrolledInUnit(3L));

        logIn(STUDENT_WITHOUT_NUMBER);
        assertFalse(access.isEnrolledInUnit(3L));

        verify(enrollmentService, never()).isEnrolled(any(), any());
    }

    @Test
    @DisplayName("teachesUnitOfEnrollment is true only when the teacher teaches the unit of the enrollment")
    void teachesUnitOfEnrollment() {
        StudentCurricularUnit enrollment = new StudentCurricularUnit(
                new Student(1L, "2024001", "Ana", "ana@x.pt", 2024),
                new CurricularUnit(3L, "SQ", "Software Quality"));
        when(enrollmentRepository.findById(10L)).thenReturn(Optional.of(enrollment));
        when(teacherRepository.existsByIdTeacherAndCurricularUnits_IdUnit(7L, 3L)).thenReturn(true);
        logIn(TEACHER);

        assertTrue(access.teachesUnitOfEnrollment(10L));
    }

    @Test
    @DisplayName("teachesUnitOfEnrollment is false for the admin, without a session or a missing enrollment")
    void teachesUnitOfEnrollmentRejected() {
        assertFalse(access.teachesUnitOfEnrollment(10L));

        logIn(ADMIN);
        assertFalse(access.teachesUnitOfEnrollment(10L));

        when(enrollmentRepository.findById(99L)).thenReturn(Optional.empty());
        logIn(TEACHER);
        assertFalse(access.teachesUnitOfEnrollment(99L));
    }
}
