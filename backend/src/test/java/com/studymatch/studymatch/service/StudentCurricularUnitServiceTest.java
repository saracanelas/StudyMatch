package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.GradeImportError;
import com.studymatch.studymatch.dto.GradeImportRequest;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentCurricularUnit;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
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
import static org.mockito.Mockito.*;

class StudentCurricularUnitServiceTest {

    private StudentCurricularUnitRepository enrollmentRepository;
    private StudentRepository studentRepository;
    private CurricularUnitRepository unitRepository;
    private GradeAverageService gradeAverageService;
    private StudentCurricularUnitService service;

    private final Student ana = new Student(1L, "1", "Ana", "a@x.pt", 2024);
    private final CurricularUnit sq = new CurricularUnit(2L, "SQ", "Software Quality");

    @BeforeEach
    void setUp() {
        enrollmentRepository = Mockito.mock(StudentCurricularUnitRepository.class);
        studentRepository = Mockito.mock(StudentRepository.class);
        unitRepository = Mockito.mock(CurricularUnitRepository.class);
        gradeAverageService = Mockito.mock(GradeAverageService.class);
        service = new StudentCurricularUnitService(enrollmentRepository, studentRepository, unitRepository, gradeAverageService);

        when(studentRepository.findById(1L)).thenReturn(Optional.of(ana));
        when(studentRepository.findById(99L)).thenReturn(Optional.empty());
        when(unitRepository.findById(2L)).thenReturn(Optional.of(sq));
        when(unitRepository.findById(99L)).thenReturn(Optional.empty());
        when(enrollmentRepository.save(any(StudentCurricularUnit.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static ResponseStatusException fails(org.junit.jupiter.api.function.Executable action) {
        return assertThrows(ResponseStatusException.class, action);
    }

    // ---- listing ----

    @Test
    @DisplayName("getAllEnrollments returns only the enrollments of active students")
    void getAll() {
        List<StudentCurricularUnit> all = List.of(new StudentCurricularUnit(ana, sq));
        when(enrollmentRepository.findByStudent_ActiveTrue()).thenReturn(all);

        assertSame(all, service.getAllEnrollments());
        // The query without the filter (which would include inactive students) is not used
        verify(enrollmentRepository, never()).findAll();
    }

    @Test
    @DisplayName("Lists the enrollments of a unit (active students only) and of a student")
    void listByUnitAndStudent() {
        List<StudentCurricularUnit> list = List.of(new StudentCurricularUnit(ana, sq));
        when(enrollmentRepository.findByCurricularUnit_IdUnitAndStudent_ActiveTrue(2L)).thenReturn(list);
        when(enrollmentRepository.findByStudent_IdStudent(1L)).thenReturn(list);

        // The same enrollments come back for the unit and for the student
        assertEquals(list, service.getEnrollmentsOfUnit(2L));
        assertSame(list, service.getEnrollmentsOfStudent(1L));
    }

    @Test
    @DisplayName("The enrollments of an inactive student are hidden (empty list), although they are kept")
    void inactiveStudentHasNoVisibleEnrollments() {
        // Ana was deactivated; her enrollment with a grade is still in the database
        ana.setActive(false);
        when(enrollmentRepository.findByStudent_IdStudent(1L)).thenReturn(List.of(new StudentCurricularUnit(ana, sq)));

        assertTrue(service.getEnrollmentsOfStudent(1L).isEmpty());
    }

    @Test
    @DisplayName("The enrollments of a unit come with the most recent academic year first")
    void listByUnitNewestYearFirst() {
        // Ana took SQ in 2025/26 and again in 2026/27; the repository returns the old one first
        StudentCurricularUnit lastYear = new StudentCurricularUnit(ana, sq, "2025/26");
        StudentCurricularUnit thisYear = new StudentCurricularUnit(ana, sq, "2026/27");
        when(enrollmentRepository.findByCurricularUnit_IdUnitAndStudent_ActiveTrue(2L)).thenReturn(List.of(lastYear, thisYear));

        // 2026/27 is listed first
        assertEquals(List.of(thisYear, lastYear), service.getEnrollmentsOfUnit(2L));
    }

    @Test
    @DisplayName("Listing for a unit or student that does not exist fails with 404")
    void listMissing() {
        assertEquals(HttpStatus.NOT_FOUND, fails(() -> service.getEnrollmentsOfUnit(99L)).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, fails(() -> service.getEnrollmentsOfStudent(99L)).getStatusCode());
    }

    // ---- enroll ----

    @Test
    @DisplayName("enroll saves a new enrollment without a grade")
    void enroll() {
        StudentCurricularUnit result = service.enroll(1L, 2L);

        assertSame(ana, result.getStudent());
        assertSame(sq, result.getCurricularUnit());
        assertNull(result.getCuGrade());
        verify(enrollmentRepository).save(result);
    }

    @Test
    @DisplayName("enroll fails with 409 for a deactivated student and saves nothing")
    void enrollDeactivatedStudent() {
        // Ana was deactivated by the administrator
        ana.setActive(false);

        ResponseStatusException e = fails(() -> service.enroll(1L, 2L));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        assertEquals("Ana está desativado(a). Ative-o(a) primeiro.", e.getReason());
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    @DisplayName("enroll fails with 400 when an id is missing")
    void enrollMissingIds() {
        assertEquals(HttpStatus.BAD_REQUEST, fails(() -> service.enroll(null, 2L)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, fails(() -> service.enroll(1L, null)).getStatusCode());
    }

    @Test
    @DisplayName("enroll fails with 404 when the student or the unit does not exist")
    void enrollMissingEntities() {
        assertEquals(HttpStatus.NOT_FOUND, fails(() -> service.enroll(99L, 2L)).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, fails(() -> service.enroll(1L, 99L)).getStatusCode());
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    @DisplayName("enroll fails with 409 when the student is already enrolled in the unit this academic year")
    void enrollDuplicate() {
        // Ana (1) is already enrolled in unit 2 in the current academic year
        String year = AcademicYears.current();
        when(enrollmentRepository.existsByStudent_IdStudentAndCurricularUnit_IdUnitAndAcademicYear(1L, 2L, year))
                .thenReturn(true);

        ResponseStatusException ex = fails(() -> service.enroll(1L, 2L));

        // 409 naming the student and the year, and nothing is saved
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertTrue(ex.getReason().contains("Ana"));
        assertTrue(ex.getReason().contains(year));
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    @DisplayName("enroll creates the enrollment in the current academic year, even if the student took the unit before")
    void enrollInCurrentYear() {
        // Ana (1) was enrolled in unit 2 in an earlier year, but not this year
        String year = AcademicYears.current();
        when(enrollmentRepository.existsByStudent_IdStudentAndCurricularUnit_IdUnitAndAcademicYear(1L, 2L, year))
                .thenReturn(false);

        StudentCurricularUnit enrollment = service.enroll(1L, 2L);

        // A new enrollment of this year, without grade
        assertEquals(year, enrollment.getAcademicYear());
        assertNull(enrollment.getCuGrade());
        verify(enrollmentRepository).save(enrollment);
    }

    // ---- grades ----

    @Test
    @DisplayName("setGrade registers the grade and recalculates the student's average")
    void setGrade() {
        StudentCurricularUnit enrollment = new StudentCurricularUnit(ana, sq);
        when(enrollmentRepository.findById(7L)).thenReturn(Optional.of(enrollment));

        StudentCurricularUnit result = service.setGrade(7L, 17.5);

        assertEquals(17.5, result.getCuGrade());
        verify(gradeAverageService).recalculate(ana);
    }

    @Test
    @DisplayName("setGrade accepts 0, 20 and null (clears the grade)")
    void setGradeBoundaries() {
        StudentCurricularUnit enrollment = new StudentCurricularUnit(ana, sq);
        when(enrollmentRepository.findById(7L)).thenReturn(Optional.of(enrollment));

        assertEquals(0.0, service.setGrade(7L, 0.0).getCuGrade());
        assertEquals(20.0, service.setGrade(7L, 20.0).getCuGrade());
        assertNull(service.setGrade(7L, null).getCuGrade());
    }

    @Test
    @DisplayName("setGrade refuses grades outside 0-20 with 400 without touching the enrollment")
    void setGradeOutOfRange() {
        assertEquals(HttpStatus.BAD_REQUEST, fails(() -> service.setGrade(7L, -1.0)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, fails(() -> service.setGrade(7L, 20.5)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, fails(() -> service.setGrade(7L, Double.NaN)).getStatusCode());
        verifyNoInteractions(enrollmentRepository, gradeAverageService);
    }

    @Test
    @DisplayName("setGrade for an enrollment that does not exist fails with 404")
    void setGradeMissing() {
        when(enrollmentRepository.findById(99L)).thenReturn(Optional.empty());

        assertEquals(HttpStatus.NOT_FOUND, fails(() -> service.setGrade(99L, 10.0)).getStatusCode());
    }

    // ---- unenroll ----

    @Test
    @DisplayName("unenroll deletes the enrollment and recalculates the student's average")
    void unenroll() {
        StudentCurricularUnit enrollment = new StudentCurricularUnit(ana, sq);
        when(enrollmentRepository.findById(7L)).thenReturn(Optional.of(enrollment));

        service.unenroll(7L);

        verify(enrollmentRepository).delete(enrollment);
        verify(gradeAverageService).recalculate(ana);
    }

    @Test
    @DisplayName("setGrade fails with 409 for an inactive student and the grade does not change")
    void setGradeOfInactiveStudent() {
        // Ana had 12 in SQ and was then deactivated
        StudentCurricularUnit enrollment = new StudentCurricularUnit(ana, sq);
        enrollment.setCuGrade(12.0);
        ana.setActive(false);
        when(enrollmentRepository.findById(7L)).thenReturn(Optional.of(enrollment));

        ResponseStatusException e = fails(() -> service.setGrade(7L, 18.0));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        // Still 12, nothing saved and the average not recalculated
        assertEquals(12.0, enrollment.getCuGrade());
        verify(enrollmentRepository, never()).save(any());
        verifyNoInteractions(gradeAverageService);
    }

    @Test
    @DisplayName("unenroll fails with 409 for an inactive student, so their hidden history is not deleted")
    void unenrollInactiveStudent() {
        StudentCurricularUnit enrollment = new StudentCurricularUnit(ana, sq);
        ana.setActive(false);
        when(enrollmentRepository.findById(7L)).thenReturn(Optional.of(enrollment));

        assertEquals(HttpStatus.CONFLICT, fails(() -> service.unenroll(7L)).getStatusCode());
        verify(enrollmentRepository, never()).delete(any());
    }

    @Test
    @DisplayName("unenroll of an enrollment that does not exist fails with 404")
    void unenrollMissing() {
        when(enrollmentRepository.findById(99L)).thenReturn(Optional.empty());

        assertEquals(HttpStatus.NOT_FOUND, fails(() -> service.unenroll(99L)).getStatusCode());
    }

    @Test
    @DisplayName("getGradesOfStudentNumber returns the units of the student with their grades and the average")
    void gradesOfStudentNumber() {
        // Ana has 14 in SQ and no grade yet in AA
        ana.setGradeAverage(14.0);
        StudentCurricularUnit graded = new StudentCurricularUnit(ana, sq);
        graded.setCuGrade(14.0);
        StudentCurricularUnit notGraded = new StudentCurricularUnit(ana, new CurricularUnit(3L, "AA", "Algoritmos"));
        when(studentRepository.findByNumberStudent("1")).thenReturn(ana);
        when(enrollmentRepository.findByStudent_IdStudent(1L)).thenReturn(List.of(graded, notGraded));

        var result = service.getGradesOfStudentNumber("1");

        // Her stored average and both units, sorted by name, with the grade or null
        assertEquals(14.0, result.gradeAverage());
        assertEquals(2, result.units().size());
        assertEquals("Algoritmos", result.units().get(0).nameUnit());   // sorted by name
        assertNull(result.units().get(0).grade());
        assertEquals("Software Quality", result.units().get(1).nameUnit());
        assertEquals(14.0, result.units().get(1).grade());
    }

    @Test
    @DisplayName("getGradesOfStudentNumber shows a unit taken twice once, with the best grade and its year")
    void gradesOfStudentNumberBestGrade() {
        // Ana failed SQ in 2025/26 with 7 and passed it in 2026/27 with 13
        StudentCurricularUnit failed = new StudentCurricularUnit(ana, sq, "2025/26");
        failed.setCuGrade(7.0);
        StudentCurricularUnit passed = new StudentCurricularUnit(ana, sq, "2026/27");
        passed.setCuGrade(13.0);
        when(studentRepository.findByNumberStudent("1")).thenReturn(ana);
        when(enrollmentRepository.findByStudent_IdStudent(1L)).thenReturn(List.of(failed, passed));

        var result = service.getGradesOfStudentNumber("1");

        // One line for SQ, with the 13 of 2026/27
        assertEquals(1, result.units().size());
        assertEquals(13.0, result.units().get(0).grade());
        assertEquals("2026/27", result.units().get(0).academicYear());
    }

    @Test
    @DisplayName("getGradesOfStudentNumber fails with 404 for an unknown student number")
    void gradesOfUnknownStudentNumber() {
        when(studentRepository.findByNumberStudent("999")).thenReturn(null);

        assertEquals(HttpStatus.NOT_FOUND, fails(() -> service.getGradesOfStudentNumber("999")).getStatusCode());
    }
    // ---- grades import (CSV) ----

    /** One line of a grades file. */
    private static GradeImportRequest.Row row(int line, String number, Double grade) {
        return new GradeImportRequest.Row(line, number, grade);
    }

    /** Ana's enrollment in SQ this academic year, without grade. */
    private StudentCurricularUnit anaInSqThisYear() {
        StudentCurricularUnit enrollment = new StudentCurricularUnit(ana, sq);
        when(enrollmentRepository.findByStudent_NumberStudentAndCurricularUnit_IdUnitAndAcademicYear(
                "1", 2L, AcademicYears.current())).thenReturn(Optional.of(enrollment));
        return enrollment;
    }

    @Test
    @DisplayName("importGrades registers every grade of the file and recalculates the averages")
    void importGrades() {
        // Ana (1) and Rui (2) are enrolled in SQ this year
        StudentCurricularUnit anaEnrollment = anaInSqThisYear();
        Student rui = new Student(3L, "2", "Rui", "r@x.pt", 2024);
        StudentCurricularUnit ruiEnrollment = new StudentCurricularUnit(rui, sq);
        when(enrollmentRepository.findByStudent_NumberStudentAndCurricularUnit_IdUnitAndAcademicYear(
                "2", 2L, AcademicYears.current())).thenReturn(Optional.of(ruiEnrollment));

        // The file gives Ana 15.5 and Rui 9 (with spaces around Rui's number)
        int imported = service.importGrades(2L, new GradeImportRequest(List.of(row(2, "1", 15.5), row(3, " 2 ", 9.0))));

        // Both grades are saved and both averages recalculated
        assertEquals(2, imported);
        assertEquals(15.5, anaEnrollment.getCuGrade());
        assertEquals(9.0, ruiEnrollment.getCuGrade());
        verify(gradeAverageService).recalculate(ana);
        verify(gradeAverageService).recalculate(rui);
    }

    @Test
    @DisplayName("importGrades replaces a grade the student already had this year")
    void importGradesReplaces() {
        // Ana already has 10 in SQ this year
        StudentCurricularUnit anaEnrollment = anaInSqThisYear();
        anaEnrollment.setCuGrade(10.0);

        service.importGrades(2L, new GradeImportRequest(List.of(row(2, "1", 14.0))));

        // The file's 14 replaces the 10
        assertEquals(14.0, anaEnrollment.getCuGrade());
    }

    @Test
    @DisplayName("importGrades is all or nothing: one invalid line and no grade changes; every error has its line")
    void importGradesAllOrNothing() {
        // Line 2 is valid (Ana); lines 3-7 each have a different problem
        StudentCurricularUnit anaEnrollment = anaInSqThisYear();
        GradeImportRequest request = new GradeImportRequest(List.of(
                row(2, "1", 15.0),
                row(3, "", 12.0),        // no student number
                row(4, "1", 13.0),       // Ana again
                row(5, "77", null),      // no grade
                row(6, "78", 21.0),      // out of range
                row(7, "79", 12.0)));    // not enrolled in SQ this year

        InvalidGradeImportException ex = assertThrows(InvalidGradeImportException.class,
                () -> service.importGrades(2L, request));

        // Every invalid line is reported, in order, with its line number and reason
        assertEquals(List.of(3, 4, 5, 6, 7), ex.getErrors().stream().map(GradeImportError::line).toList());
        assertTrue(ex.getErrors().get(1).message().contains("linha 2"));
        assertTrue(ex.getErrors().get(3).message().contains("entre 0 e 20"));
        assertTrue(ex.getErrors().get(4).message().contains("não está inscrito em SQ"));
        assertTrue(ex.getMessage().startsWith("Nenhuma nota foi registada"));
        // Ana's valid line was not applied either: nothing is saved and no average changes
        assertNull(anaEnrollment.getCuGrade());
        verify(enrollmentRepository, never()).save(any());
        verify(gradeAverageService, never()).recalculate(any());
    }

    @Test
    @DisplayName("importGrades treats a deactivated student as not enrolled, and changes no grade")
    void importGradesInactiveStudent() {
        // Ana is enrolled in SQ this year, but was deactivated: her history is hidden from the teacher
        StudentCurricularUnit anaEnrollment = anaInSqThisYear();
        ana.setActive(false);

        InvalidGradeImportException ex = assertThrows(InvalidGradeImportException.class,
                () -> service.importGrades(2L, new GradeImportRequest(List.of(row(2, "1", 15.0)))));

        // The same error as for a student who is not enrolled, so the teacher learns nothing about her
        assertTrue(ex.getErrors().get(0).message().contains("não está inscrito em SQ"));
        assertNull(anaEnrollment.getCuGrade());
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    @DisplayName("importGrades without a line number uses the position in the file (the header is line 1)")
    void importGradesWithoutLine() {
        // The only row has no line number and no student number
        GradeImportRequest request = new GradeImportRequest(List.of(new GradeImportRequest.Row(null, null, 12.0)));

        InvalidGradeImportException ex = assertThrows(InvalidGradeImportException.class,
                () -> service.importGrades(2L, request));

        // First data row of the file: line 2
        assertEquals(2, ex.getErrors().get(0).line());
    }

    @Test
    @DisplayName("importGrades fails with 400 for an empty or too large file and with 404 for an unknown unit")
    void importGradesRefused() {
        // No grades at all (null body, null list, empty list)
        assertEquals(HttpStatus.BAD_REQUEST, fails(() -> service.importGrades(2L, null)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                fails(() -> service.importGrades(2L, new GradeImportRequest(null))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                fails(() -> service.importGrades(2L, new GradeImportRequest(List.of()))).getStatusCode());
        // One grade more than the limit
        List<GradeImportRequest.Row> tooMany = java.util.stream.IntStream
                .range(0, StudentCurricularUnitService.MAX_IMPORT_SIZE + 1)
                .mapToObj(i -> row(i + 2, "n" + i, 10.0)).toList();
        assertEquals(HttpStatus.BAD_REQUEST,
                fails(() -> service.importGrades(2L, new GradeImportRequest(tooMany))).getStatusCode());
        // Unit 99 does not exist
        assertEquals(HttpStatus.NOT_FOUND, fails(() -> service.importGrades(99L,
                new GradeImportRequest(List.of(row(2, "1", 10.0))))).getStatusCode());
        verify(enrollmentRepository, never()).save(any());
    }
}
