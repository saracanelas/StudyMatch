package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.StudentProfileResponse;
import com.studymatch.studymatch.dto.StudentProfileResponse.UnitGrade;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentCurricularUnit;
import com.studymatch.studymatch.repository.StudentCurricularUnitRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StudentProfileServiceTest {

    private Student student;
    private StudentRepository studentRepository;
    private StudentCurricularUnitRepository enrollmentRepository;
    private StudentProfileService service;

    @BeforeEach
    void setUp() {
        student = new Student(1L, "2024001", "Ana", "ana@x.pt", 2024);
        studentRepository = Mockito.mock(StudentRepository.class);
        enrollmentRepository = Mockito.mock(StudentCurricularUnitRepository.class);
        service = new StudentProfileService(studentRepository, enrollmentRepository);
    }

    private StudentCurricularUnit graded(String code, int ects, Double grade) {
        CurricularUnit unit = new CurricularUnit(null, code, "Unit " + code);
        unit.setEcts(ects);
        StudentCurricularUnit enrollment = new StudentCurricularUnit(student, unit);
        enrollment.setCuGrade(grade);
        return enrollment;
    }

    private StudentProfileResponse profileOf(StudentCurricularUnit... enrollments) {
        return StudentProfileService.buildProfile(student, List.of(enrollments));
    }

    @Test
    @DisplayName("A student without enrollments has an empty profile")
    void noEnrollmentsIsEmpty() {
        StudentProfileResponse profile = profileOf();

        assertNull(profile.gradeAverage());
        assertTrue(profile.grades().isEmpty());
    }

    @Test
    @DisplayName("Enrollments without a grade leave the profile empty")
    void ungradedEnrollmentsAreEmpty() {
        StudentProfileResponse profile = profileOf(graded("SQ", 6, null));

        assertNull(profile.gradeAverage());
        assertTrue(profile.grades().isEmpty());
    }

    @Test
    @DisplayName("The profile has the grades and the average kept in the student (not recalculated)")
    void gradesAndAverage() {
        student.setGradeAverage(14.5);

        StudentProfileResponse profile = profileOf(graded("A", 3, 10.0), graded("B", 9, 16.0));

        assertEquals(14.5, profile.gradeAverage());
        assertEquals(List.of(new UnitGrade(null, "A", "Unit A", 3, 10.0), new UnitGrade(null, "B", "Unit B", 9, 16.0)),
                profile.grades());
    }

    @Test
    @DisplayName("Units without a grade are left out of the profile")
    void ungradedUnitsAreLeftOut() {
        StudentProfileResponse profile = profileOf(graded("A", 6, 12.0), graded("B", 6, null));

        assertEquals(List.of(new UnitGrade(null, "A", "Unit A", 6, 12.0)), profile.grades());
    }

    @Test
    @DisplayName("A grade outside 0-20 makes the calculation fail")
    void invalidGradeFails() {
        assertThrows(IllegalArgumentException.class, () -> profileOf(graded("A", 6, 21.0)));
        assertThrows(IllegalArgumentException.class, () -> profileOf(graded("A", 6, -1.0)));
    }

    @Test
    @DisplayName("calculateProfile reads the student and their enrollments")
    void calculateProfileUsesRepositories() {
        student.setGradeAverage(18.0);
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));
        when(enrollmentRepository.findByStudent_IdStudent(1L)).thenReturn(List.of(graded("BD", 6, 18.0)));

        StudentProfileResponse profile = service.calculateProfile(1L);

        assertEquals(1L, profile.idStudent());
        assertEquals("2024001", profile.numberStudent());
        assertEquals(18.0, profile.gradeAverage());
    }

    @Test
    @DisplayName("calculateProfile fails with 409 for an inactive student and does not read their grades")
    void inactiveStudentIs409() {
        // Ana was deactivated: her grades are kept, but the profile is not calculated from them
        student.setActive(false);
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.calculateProfile(1L));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        verify(enrollmentRepository, never()).findByStudent_IdStudent(any());
    }

    @Test
    @DisplayName("calculateProfile fails with 404 for an unknown student")
    void unknownStudentIs404() {
        when(studentRepository.findById(9L)).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.calculateProfile(9L));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    @DisplayName("calculateProfile fails with 422 when a stored grade is invalid")
    void invalidStoredGradeIs422() {
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));
        when(enrollmentRepository.findByStudent_IdStudent(1L)).thenReturn(List.of(graded("BD", 6, 25.0)));

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.calculateProfile(1L));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, e.getStatusCode());
    }
}
