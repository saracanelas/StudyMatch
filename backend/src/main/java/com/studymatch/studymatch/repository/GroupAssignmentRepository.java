package com.studymatch.studymatch.repository;

import com.studymatch.studymatch.model.GroupAssignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * The group assignments of the curricular units (issue #115).
 */
public interface GroupAssignmentRepository extends JpaRepository<GroupAssignment, Long> {

    /**
     * Every assignment of a unit, newest academic year first and, in each year, oldest assignment first.
     */
    List<GroupAssignment> findByCurricularUnitIdUnitOrderByAcademicYearDescCreatedAtAscIdAssignmentAsc(Long idUnit);

    /**
     * The assignments of a unit in one academic year, oldest first.
     */
    List<GroupAssignment> findByCurricularUnitIdUnitAndAcademicYearOrderByCreatedAtAscIdAssignmentAsc(Long idUnit,
                                                                                                   String academicYear);

    /**
     * True if the unit already has an assignment with this name in the academic year (names are compared
     * without case).
     */
    boolean existsByCurricularUnitIdUnitAndAcademicYearAndNameIgnoreCase(Long idUnit, String academicYear, String name);
}
