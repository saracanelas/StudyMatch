package com.studymatch.studymatch.security;

import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentCurricularUnit;
import com.studymatch.studymatch.model.UserRole;
import com.studymatch.studymatch.repository.GroupAssignmentRepository;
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
    private GroupAssignmentRepository assignmentRepository;

    @BeforeEach
    void setUp() {
        teacherRepository = Mockito.mock(TeacherRepository.class);
        enrollmentService = Mockito.mock(EnrollmentService.class);
        enrollmentRepository = Mockito.mock(StudentCurricularUnitRepository.class);
        assignmentRepository = Mockito.mock(GroupAssignmentRepository.class);
        access = new AccessControl(teacherRepository, enrollmentService, enrollmentRepository, assignmentRepository);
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
        // Ana (student 20240001) is logged in
        logIn(STUDENT);

        // Her own number is accepted, another student's number is not
        assertTrue(access.isOwnStudentNumber("20240001"));
        assertFalse(access.isOwnStudentNumber("20240002"));
    }

    @Test
    @DisplayName("isOwnStudentNumber is false without a session, for another role or for a student without number")
    void ownStudentNumberRejected() {
        // Nobody logged in
        assertFalse(access.isOwnStudentNumber("20240001"));

        // A teacher is never the owner of a student number
        logIn(TEACHER);
        assertFalse(access.isOwnStudentNumber("20240001"));

        // A student session without a number (should not happen) matches no number
        logIn(STUDENT_WITHOUT_NUMBER);
        assertFalse(access.isOwnStudentNumber("20240001"));
    }

    @Test
    @DisplayName("A principal that is not an AuthResult (e.g. a plain user name) counts as no user")
    void unknownPrincipal() {
        // The principal is the plain text "20240001", not an AuthResult from our login
        logIn("20240001", "STUDENT");

        // Even with the same text as the number, it is not trusted
        assertFalse(access.isOwnStudentNumber("20240001"));
    }

    // ---------- isOwnTeacherId ----------

    @Test
    @DisplayName("isOwnTeacherId is true only for the logged-in teacher's own id")
    void ownTeacherId() {
        // Rui (teacher 7) is logged in
        logIn(TEACHER);

        // His own id is accepted, teacher 8 is not
        assertTrue(access.isOwnTeacherId(7L));
        assertFalse(access.isOwnTeacherId(8L));
    }

    @Test
    @DisplayName("isOwnTeacherId is false without a session or for another role with the same id")
    void ownTeacherIdRejected() {
        // Nobody logged in
        assertFalse(access.isOwnTeacherId(7L));

        // A student whose user id is also 7 is not teacher 7
        logIn(new AuthResult(UserRole.STUDENT, 7L, "Ana", "ana@studymatch.pt", "20240001"));
        assertFalse(access.isOwnTeacherId(7L));
    }

    // ---------- teachesUnit ----------

    @Test
    @DisplayName("teachesUnit asks the database whether the logged-in teacher teaches the unit")
    void teachesUnit() {
        // Teacher 7 teaches unit 3 but not unit 4
        when(teacherRepository.existsByIdTeacherAndCurricularUnits_IdUnit(7L, 3L)).thenReturn(true);
        when(teacherRepository.existsByIdTeacherAndCurricularUnits_IdUnit(7L, 4L)).thenReturn(false);
        logIn(TEACHER);

        // The answer follows the database
        assertTrue(access.teachesUnit(3L));
        assertFalse(access.teachesUnit(4L));
    }

    @Test
    @DisplayName("teachesUnit is false without a session or for another role, without asking the database")
    void teachesUnitRejected() {
        // Nobody logged in
        assertFalse(access.teachesUnit(3L));

        // The admin does not teach units
        logIn(ADMIN);
        assertFalse(access.teachesUnit(3L));

        // In both cases the answer came from the session alone
        verify(teacherRepository, never()).existsByIdTeacherAndCurricularUnits_IdUnit(any(), any());
    }

    // ---------- Group assignments (issue #115) ----------

    /** Assignment 5 is "Projeto 1" of unit 3 (SQ) in 2026/27; assignment 6 does not exist. */
    private void givenAssignment() {
        GroupAssignment assignment = new GroupAssignment(new CurricularUnit(3L, "SQ", "Software Quality"),
                "2026/27", "Projeto 1", null);
        when(assignmentRepository.findById(5L)).thenReturn(Optional.of(assignment));
        when(assignmentRepository.findById(6L)).thenReturn(Optional.empty());
    }

    @Test
    @DisplayName("teachesAssignment is true only when the logged-in teacher teaches the unit of the assignment")
    void teachesAssignment() {
        givenAssignment();
        // Teacher 7 teaches unit 3
        when(teacherRepository.existsByIdTeacherAndCurricularUnits_IdUnit(7L, 3L)).thenReturn(true);
        logIn(TEACHER);

        assertTrue(access.teachesAssignment(5L));
        // An assignment that does not exist is not taught by anyone
        assertFalse(access.teachesAssignment(6L));
    }

    @Test
    @DisplayName("teachesAssignment is false for a teacher of another unit, other roles and without a session")
    void teachesAssignmentRejected() {
        givenAssignment();
        // Teacher 7 does not teach unit 3
        when(teacherRepository.existsByIdTeacherAndCurricularUnits_IdUnit(7L, 3L)).thenReturn(false);
        logIn(TEACHER);
        assertFalse(access.teachesAssignment(5L));

        // Without a session and as the admin, the database is not even asked
        SecurityContextHolder.clearContext();
        assertFalse(access.teachesAssignment(5L));
        logIn(ADMIN);
        assertFalse(access.teachesAssignment(5L));
        verify(assignmentRepository, Mockito.times(1)).findById(5L);
    }

    @Test
    @DisplayName("isEnrolledInAssignment asks whether the student is enrolled in the unit in the assignment's year")
    void enrolledInAssignment() {
        givenAssignment();
        // Ana is enrolled in unit 3 in 2026/27, the year of the assignment
        when(enrollmentService.isEnrolled(3L, "20240001", "2026/27")).thenReturn(true);
        logIn(STUDENT);

        assertTrue(access.isEnrolledInAssignment(5L));
        // An assignment that does not exist: false
        assertFalse(access.isEnrolledInAssignment(6L));
    }

    @Test
    @DisplayName("isEnrolledInAssignment is false for a student of another year, other roles and without a number")
    void enrolledInAssignmentRejected() {
        givenAssignment();
        // Ana is not enrolled in unit 3 in 2026/27 (e.g. she took it in another year)
        when(enrollmentService.isEnrolled(3L, "20240001", "2026/27")).thenReturn(false);
        logIn(STUDENT);
        assertFalse(access.isEnrolledInAssignment(5L));

        // Without a session, as a teacher or as a student without number: false, without asking the enrollments
        SecurityContextHolder.clearContext();
        assertFalse(access.isEnrolledInAssignment(5L));
        logIn(TEACHER);
        assertFalse(access.isEnrolledInAssignment(5L));
        logIn(STUDENT_WITHOUT_NUMBER);
        assertFalse(access.isEnrolledInAssignment(5L));
        verify(enrollmentService, Mockito.times(1)).isEnrolled(any(), any(), any());
    }

    @Test
    @DisplayName("teachesUnitOfEnrollment is true only when the teacher teaches the unit of the enrollment")
    void teachesUnitOfEnrollment() {
        // Enrollment 10 is Ana in unit 3, and teacher 7 teaches unit 3
        StudentCurricularUnit enrollment = new StudentCurricularUnit(
                new Student(1L, "2024001", "Ana", "ana@x.pt", 2024),
                new CurricularUnit(3L, "SQ", "Software Quality"));
        when(enrollmentRepository.findById(10L)).thenReturn(Optional.of(enrollment));
        when(teacherRepository.existsByIdTeacherAndCurricularUnits_IdUnit(7L, 3L)).thenReturn(true);
        logIn(TEACHER);

        // So teacher 7 may grade enrollment 10
        assertTrue(access.teachesUnitOfEnrollment(10L));
    }

    @Test
    @DisplayName("teachesUnitOfEnrollment is false for the admin, without a session or a missing enrollment")
    void teachesUnitOfEnrollmentRejected() {
        // Nobody logged in
        assertFalse(access.teachesUnitOfEnrollment(10L));

        // The admin does not teach (and cannot grade)
        logIn(ADMIN);
        assertFalse(access.teachesUnitOfEnrollment(10L));

        // A teacher, but enrollment 99 does not exist
        when(enrollmentRepository.findById(99L)).thenReturn(Optional.empty());
        logIn(TEACHER);
        assertFalse(access.teachesUnitOfEnrollment(99L));
    }
}
