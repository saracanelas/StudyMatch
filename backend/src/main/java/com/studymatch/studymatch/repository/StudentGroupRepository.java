package com.studymatch.studymatch.repository;

import com.studymatch.studymatch.model.StudentGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StudentGroupRepository extends JpaRepository<StudentGroup, Long> {

    /**
     * Returns the place of a student in the saved groups of an assignment, active or not, if they are in one.
     */
    Optional<StudentGroup> findByGroupAssignmentIdAssignmentAndStudentNumber(Long idAssignment, String studentNumber);

    /**
     * Returns the places of a student in the groups of every assignment of a unit in one academic year, active or
     * not (one per assignment whose groups were saved with the student).
     */
    List<StudentGroup> findByGroupAssignmentCurricularUnitIdUnitAndGroupAssignmentAcademicYearAndStudentNumber(
            Long idUnit, String academicYear, String studentNumber);
}
