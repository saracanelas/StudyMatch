package com.studymatch.studymatch.repository;

import com.studymatch.studymatch.model.StudentGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface StudentGroupRepository extends JpaRepository<StudentGroup, Long> {

    /**
     * Returns the place of a student in the saved groups of a curricular unit, active or not, if they are in one.
     */
    Optional<StudentGroup> findByGroupCurricularUnitIdUnitAndStudentNumber(Long idUnit, String studentNumber);
}
