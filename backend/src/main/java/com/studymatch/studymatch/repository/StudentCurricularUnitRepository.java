package com.studymatch.studymatch.repository;

import com.studymatch.studymatch.model.StudentCurricularUnit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StudentCurricularUnitRepository extends JpaRepository<StudentCurricularUnit, Long> {

    /**
     * Returns the enrollments of the student with the given id.
     */
    List<StudentCurricularUnit> findByStudent_IdStudent(Long idStudent);

    /**
     * Returns the enrollments in the curricular unit with the given id, of every student (also the inactive ones,
     * whose averages still have to be kept up to date).
     */
    List<StudentCurricularUnit> findByCurricularUnit_IdUnit(Long idUnit);

    /**
     * Returns the enrollments in the curricular unit with the given id of the active students only: the history of
     * a deactivated student is kept but not shown to anyone.
     */
    List<StudentCurricularUnit> findByCurricularUnit_IdUnitAndStudent_ActiveTrue(Long idUnit);

    /**
     * Returns every enrollment of the active students only.
     */
    List<StudentCurricularUnit> findByStudent_ActiveTrue();

    /**
     * Returns true if the student is already enrolled in the curricular unit in the given academic year.
     */
    boolean existsByStudent_IdStudentAndCurricularUnit_IdUnitAndAcademicYear(Long idStudent, Long idUnit,
                                                                            String academicYear);

    /**
     * Returns the enrollment of a student, by number, in a curricular unit in the given academic year, if any.
     */
    Optional<StudentCurricularUnit> findByStudent_NumberStudentAndCurricularUnit_IdUnitAndAcademicYear(
            String numberStudent, Long idUnit, String academicYear);
}
