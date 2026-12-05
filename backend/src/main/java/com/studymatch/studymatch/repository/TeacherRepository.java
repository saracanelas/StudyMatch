package com.studymatch.studymatch.repository;

import com.studymatch.studymatch.model.Teacher;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TeacherRepository extends JpaRepository<Teacher, Long> {

    /**
     * Returns the teacher with exactly this e-mail, or null if there is none.
     */
    Teacher findByEmailTeacher(String emailTeacher);

    /** Checks whether the teacher teaches the course unit with this ID. */
    boolean existsByIdTeacherAndCurricularUnits_IdUnit(Long idTeacher, Long idUnit);
}