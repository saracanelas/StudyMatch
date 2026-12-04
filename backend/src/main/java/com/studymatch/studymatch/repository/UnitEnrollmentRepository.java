package com.studymatch.studymatch.repository;

import com.studymatch.studymatch.model.UnitEnrollment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * The students associated with each curricular unit.
 */
public interface UnitEnrollmentRepository extends JpaRepository<UnitEnrollment, Long> {

    /**
     * Returns the active (true) or inactive (false) students of a curricular unit, ordered by student number.
     */
    List<UnitEnrollment> findByCurricularUnitIdUnitAndActiveOrderByStudentNumber(Long idUnit, boolean active);

    /**
     * Returns the units a student is actively associated with.
     */
    List<UnitEnrollment> findByStudentNumberAndActiveTrue(String studentNumber);

    /**
     * Returns the association between a unit and a student, active or not, if any.
     */
    Optional<UnitEnrollment> findByCurricularUnitIdUnitAndStudentNumber(Long idUnit, String studentNumber);

    /**
     * Returns true if the student is actively associated with the unit.
     */
    boolean existsByCurricularUnitIdUnitAndStudentNumberAndActiveTrue(Long idUnit, String studentNumber);

    /**
     * Returns how many active students the unit has.
     */
    long countByCurricularUnitIdUnitAndActiveTrue(Long idUnit);
}
