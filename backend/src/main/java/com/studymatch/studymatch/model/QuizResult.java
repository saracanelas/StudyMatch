package com.studymatch.studymatch.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Answers a student gave in the cold-start quiz (entity Quizz_Student of the UML).
 * Each student has at most one result: answering the quiz again replaces the answers.
 * Only the profile chosen in each question is stored; the scores are calculated from it.
 */
@Entity
@Table(name = "quiz_results")
public class QuizResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idQuizResult;

    @OneToOne(optional = false)
    @JoinColumn(name = "idStudent", nullable = false, unique = true)
    private Student student;

    // Stored in table quiz_result_answers; question_index 0 = first question
    @ElementCollection
    @CollectionTable(name = "quiz_result_answers", joinColumns = @JoinColumn(name = "id_quiz_result"))
    @OrderColumn(name = "question_index")
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private List<QuizRole> answers = new ArrayList<>();

    @Column(nullable = false)
    private LocalDateTime completedAt;

    /**
     * Empty constructor required by JPA.
     */
    public QuizResult() {}

    /**
     * Creates the result of a student with the profile chosen in each question.
     */
    public QuizResult(Student student, List<QuizRole> answers) {
        this.student = student;
        replaceAnswers(answers);
    }

    /**
     * Replaces the answers (when the quiz is answered again) and updates the completion date.
     */
    public void replaceAnswers(List<QuizRole> answers) {
        this.answers.clear();
        this.answers.addAll(answers);
        this.completedAt = LocalDateTime.now();
    }

    /**
     * Returns the result id.
     */
    public Long getIdQuizResult() {
        return idQuizResult;
    }

    /**
     * Returns the student who answered the quiz.
     */
    public Student getStudent() {
        return student;
    }

    /**
     * Returns the profile chosen in each question, in the order of the questions.
     */
    public List<QuizRole> getAnswers() {
        return answers;
    }

    /**
     * Returns when the quiz was last answered.
     */
    public LocalDateTime getCompletedAt() {
        return completedAt;
    }
}
