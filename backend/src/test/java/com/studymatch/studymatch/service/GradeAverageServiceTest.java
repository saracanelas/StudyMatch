package com.studymatch.studymatch.service;

import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentCurricularUnit;
import com.studymatch.studymatch.repository.StudentCurricularUnitRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GradeAverageServiceTest {

    private StudentCurricularUnitRepository repository;
    private GradeAverageService service;

    @BeforeEach
    void setUp() {
        repository = Mockito.mock(StudentCurricularUnitRepository.class);
        service = new GradeAverageService(repository);
    }

    private static StudentCurricularUnit graded(Student student, int ects, Double grade) {
        CurricularUnit unit = new CurricularUnit(null, "U" + ects, "Unit");
        unit.setEcts(ects);
        StudentCurricularUnit enrollment = new StudentCurricularUnit(student, unit);
        enrollment.setCuGrade(grade);
        return enrollment;
    }

    private static StudentCurricularUnit graded(int ects, Double grade) {
        return graded(null, ects, grade);
    }

    @Test
    @DisplayName("Without enrollments or grades there is no average")
    void noGradesNoAverage() {
        assertNull(GradeAverageService.weightedAverage(List.of()));
        assertNull(GradeAverageService.weightedAverage(List.of(graded(6, null))));
    }

    @Test
    @DisplayName("Units with the same ECTS give the simple average")
    void sameEctsIsSimpleAverage() {
        assertEquals(15.0, GradeAverageService.weightedAverage(List.of(graded(6, 12.0), graded(6, 18.0))));
    }

    @Test
    @DisplayName("Units with more ECTS weigh more: (10x3 + 16x9) / 12 = 14.5")
    void weightedByEcts() {
        assertEquals(14.5, GradeAverageService.weightedAverage(List.of(graded(3, 10.0), graded(9, 16.0))));
    }

    @Test
    @DisplayName("Units without a grade are ignored")
    void ungradedIgnored() {
        assertEquals(17.0, GradeAverageService.weightedAverage(List.of(graded(6, 17.0), graded(12, null))));
    }

    @Test
    @DisplayName("The average is rounded to two decimal places")
    void rounding() {
        // (10 + 11 + 11) / 3 = 10.666... -> 10.67
        assertEquals(10.67, GradeAverageService.weightedAverage(List.of(graded(6, 10.0), graded(6, 11.0), graded(6, 11.0))));
    }

    @Test
    @DisplayName("A unit taken in two academic years counts once, with the best grade: (16x6 + 12x6) / 12 = 14")
    void bestGradeCounts() {
        // SQ (6 ECTS, id 1): 8 in 2025/26 and 16 in 2026/27; AA (6 ECTS, id 2): 12
        CurricularUnit sq = new CurricularUnit(1L, "SQ", "Software Quality");
        sq.setEcts(6);
        CurricularUnit aa = new CurricularUnit(2L, "AA", "Algoritmos");
        aa.setEcts(6);
        StudentCurricularUnit sqFailed = new StudentCurricularUnit(null, sq, "2025/26");
        sqFailed.setCuGrade(8.0);
        StudentCurricularUnit sqPassed = new StudentCurricularUnit(null, sq, "2026/27");
        sqPassed.setCuGrade(16.0);
        StudentCurricularUnit aaPassed = new StudentCurricularUnit(null, aa, "2026/27");
        aaPassed.setCuGrade(12.0);

        // SQ counts with 16 (not 8, and not twice): (16 + 12) / 2 = 14
        assertEquals(14.0, GradeAverageService.weightedAverage(List.of(sqFailed, sqPassed, aaPassed)));
        // The order of the years does not matter: a later, lower grade does not replace the best one
        StudentCurricularUnit sqLower = new StudentCurricularUnit(null, sq, "2027/28");
        sqLower.setCuGrade(10.0);
        assertEquals(14.0, GradeAverageService.weightedAverage(List.of(sqPassed, sqLower, aaPassed)));
    }

    @Test
    @DisplayName("bestPerUnit keeps the best grade of each unit; a unit never graded keeps its latest enrollment")
    void bestPerUnit() {
        // SQ: no grade in 2025/26, 11 in 2026/27; AA: no grade in either year
        CurricularUnit sq = new CurricularUnit(1L, "SQ", "Software Quality");
        CurricularUnit aa = new CurricularUnit(2L, "AA", "Algoritmos");
        StudentCurricularUnit sqOld = new StudentCurricularUnit(null, sq, "2025/26");
        StudentCurricularUnit sqNew = new StudentCurricularUnit(null, sq, "2026/27");
        sqNew.setCuGrade(11.0);
        StudentCurricularUnit aaOld = new StudentCurricularUnit(null, aa, "2025/26");
        StudentCurricularUnit aaNew = new StudentCurricularUnit(null, aa, "2026/27");

        // One per unit, in the order the units first appear: SQ with its grade, AA from 2026/27
        assertEquals(List.of(sqNew, aaNew), GradeAverageService.bestPerUnit(List.of(sqOld, aaOld, sqNew, aaNew)));
    }

    @Test
    @DisplayName("recalculate stores the average of the student's enrollments")
    void recalculateStoresAverage() {
        Student student = new Student(1L, "1", "Ana", "a@b.pt", 2024);
        when(repository.findByStudent_IdStudent(1L)).thenReturn(List.of(graded(6, 14.0), graded(6, 16.0)));

        service.recalculate(student);

        assertEquals(15.0, student.getGradeAverage());
    }

    @Test
    @DisplayName("recalculateForUnit updates every student enrolled in the unit")
    void recalculateForUnit() {
        Student ana = new Student(1L, "1", "Ana", "a@b.pt", 2024);
        Student rui = new Student(2L, "2", "Rui", "r@b.pt", 2024);
        when(repository.findByCurricularUnit_IdUnit(5L)).thenReturn(List.of(graded(ana, 6, 10.0), graded(rui, 6, 20.0)));
        when(repository.findByStudent_IdStudent(1L)).thenReturn(List.of(graded(6, 10.0)));
        when(repository.findByStudent_IdStudent(2L)).thenReturn(List.of(graded(6, 20.0)));

        service.recalculateForUnit(5L);

        assertEquals(10.0, ana.getGradeAverage());
        assertEquals(20.0, rui.getGradeAverage());
    }
}
