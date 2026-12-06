package com.studymatch.studymatch.repository;

import com.studymatch.studymatch.model.UnitEnrollment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * The students associated with each curricular unit, in each academic year (issue #115).
 */
public interface UnitEnrollmentRepository extends JpaRepository<UnitEnrollment, Long> {

    /**
     * Returns the active (true) or inactive (false) students of a unit in an academic year, ordered by number.
     */
    List<UnitEnrollment> findByCurricularUnitIdUnitAndAcademicYearAndActiveOrderByStudentNumber(Long idUnit,
                                                                                               String academicYear,
                                                                                               boolean active);

    /**
     * Returns the units a student is actively associated with in an academic year.
     */
    List<UnitEnrollment> findByStudentNumberAndAcademicYearAndActiveTrue(String studentNumber, String academicYear);

    /**
     * Returns the association between a unit and a student in an academic year, active or not, if any.
     */
    Optional<UnitEnrollment> findByCurricularUnitIdUnitAndStudentNumberAndAcademicYear(Long idUnit,
                                                                                      String studentNumber,
                                                                                      String academicYear);

    /**
     * Returns true if the student is actively associated with the unit in the academic year.
     */
    boolean existsByCurricularUnitIdUnitAndStudentNumberAndAcademicYearAndActiveTrue(Long idUnit, String studentNumber,
                                                                                     String academicYear);

    /**
     * Returns how many active students the unit has in the academic year.
     */
    long countByCurricularUnitIdUnitAndAcademicYearAndActiveTrue(Long idUnit, String academicYear);
}
