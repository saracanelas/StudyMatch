package com.studymatch.studymatch.dto;

import com.studymatch.studymatch.model.StudentCurricularUnit;

/**
 * An enrollment of a student in a curricular unit, as shown to the teacher and the administrator in the list of
 * a unit and after grading: only what the page needs (name, number and grade). It never carries the e-mail,
 * the birthday, the course or the overall grade average of the student.
 */
public record UnitEnrollmentResponse(Long idEnrollment, Long idStudent, Long idUnit,
                                     String numberStudent, String nameStudent, Double cuGrade) {

    public static UnitEnrollmentResponse from(StudentCurricularUnit enrollment) {
        return new UnitEnrollmentResponse(
                enrollment.getIdEnrollment(),
                enrollment.getStudent().getIdStudent(),
                enrollment.getCurricularUnit().getIdUnit(),
                enrollment.getStudent().getNumberStudent(),
                enrollment.getStudent().getNameStudent(),
                enrollment.getCuGrade());
    }
}
