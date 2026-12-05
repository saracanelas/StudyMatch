package com.studymatch.studymatch.repository;

import com.studymatch.studymatch.model.QuizResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface QuizResultRepository extends JpaRepository<QuizResult, Long> {

    /**
     * Returns the quiz result of the student with the given id, if they answered the quiz.
     */
    Optional<QuizResult> findByStudent_IdStudent(Long idStudent);

    /**
     * Returns the quiz results of the students with the given numbers (only of those who answered).
     */
    List<QuizResult> findByStudent_NumberStudentIn(Collection<String> studentNumbers);
}
