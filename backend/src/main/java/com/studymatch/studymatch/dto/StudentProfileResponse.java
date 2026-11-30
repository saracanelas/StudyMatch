package com.studymatch.studymatch.dto;

import com.studymatch.studymatch.model.StudentCurricularUnit;

import java.util.List;

/**
 * Profile of a student, used to form the groups.
 */
public record StudentProfileResponse(
        Long idStudent,
        String numberStudent,
        Double gradeAverage,
        List<UnitGrade> grades
) {

    /**
     * Grade of the student in one curricular unit.
     */
    public record UnitGrade(Long idUnit, String codeUnit, String nameUnit, Integer ects, Double grade) {

        /**
         * Builds the grade from an enrollment.
         */
        public static UnitGrade from(StudentCurricularUnit enrollment) {
            return new UnitGrade(
                    enrollment.getCurricularUnit().getIdUnit(),
                    enrollment.getCurricularUnit().getCodeUnit(),
                    enrollment.getCurricularUnit().getNameUnit(),
                    enrollment.getCurricularUnit().getEcts(),
                    enrollment.getCuGrade());
        }
    }
}
