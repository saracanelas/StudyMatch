package com.studymatch.studymatch.dto;

import java.util.List;

/**
 * What a student sees in "Minhas UCs": the units they are enrolled in with the grade of each one
 * (null while it was not registered) and their ECTS-weighted grade average (null while there are no grades).
 */
public record StudentGradesResponse(Double gradeAverage, List<UnitGrade> units) {

    /** One enrolled unit with the grade of the student in it. */
    public record UnitGrade(Long idUnit, String codeUnit, String nameUnit, Integer ects, Double grade) {}
}