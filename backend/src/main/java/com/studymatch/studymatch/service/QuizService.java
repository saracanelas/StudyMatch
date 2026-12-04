package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.QuizResultResponse;
import com.studymatch.studymatch.model.QuizResult;
import com.studymatch.studymatch.model.QuizRole;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.repository.QuizResultRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Cold-start quiz: stores the answers of a student and turns them into an initial profile.
 *
 * Rules:
 * - the quiz has QUESTION_COUNT questions and every one must be answered;
 * - each answer counts one point for the profile of the chosen option;
 * - the dominant profile is the one with most points (all tied profiles are returned);
 * - answering the quiz again replaces the previous answers.
 */
@Service
public class QuizService {

    /** Number of questions of the quiz; must match the questions shown by the frontend. */
    public static final int QUESTION_COUNT = 18;

    private final QuizResultRepository quizResultRepository;
    private final StudentRepository studentRepository;

    /**
     * Receives the repositories used to read the students and save their quiz results.
     */
    public QuizService(QuizResultRepository quizResultRepository, StudentRepository studentRepository) {
        this.quizResultRepository = quizResultRepository;
        this.studentRepository = studentRepository;
    }

    /**
     * Returns the initial profile of a student, or empty if they have not answered the quiz yet.
     * Fails with 404 if the student does not exist.
     */
    @Transactional(readOnly = true)
    public Optional<QuizResultResponse> getResult(String studentNumber) {
        Student student = findStudentOrThrow(studentNumber);
        return quizResultRepository.findByStudent_IdStudent(student.getIdStudent()).map(QuizService::toResponse);
    }

    /**
     * Saves the answers of a student (replacing earlier ones) and returns the initial profile.
     * Fails with 400 if not every question was answered and 404 if the student does not exist.
     */
    @Transactional
    public QuizResultResponse submit(String studentNumber, List<QuizRole> answers) {
        if (answers == null || answers.size() != QUESTION_COUNT || answers.contains(null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Responda às " + QUESTION_COUNT + " perguntas do quiz");
        }
        Student student = findStudentOrThrow(studentNumber);
        QuizResult result = quizResultRepository.findByStudent_IdStudent(student.getIdStudent())
                .orElse(null);
        if (result == null) {
            result = new QuizResult(student, answers);
        } else {
            result.replaceAnswers(answers);
        }
        return toResponse(quizResultRepository.save(result));
    }

    /**
     * Counts how many answers point to each profile; every profile is present (0 if never chosen).
     */
    public static Map<QuizRole, Integer> scoresOf(List<QuizRole> answers) {
        Map<QuizRole, Integer> scores = new EnumMap<>(QuizRole.class);
        for (QuizRole role : QuizRole.values()) {
            scores.put(role, 0);
        }
        for (QuizRole answer : answers) {
            scores.merge(answer, 1, Integer::sum);
        }
        return scores;
    }

    /**
     * Returns the profiles with the highest score, or an empty list if no question was answered.
     */
    public static List<QuizRole> dominantRoles(Map<QuizRole, Integer> scores) {
        int highest = Collections.max(scores.values());
        if (highest == 0) {
            return List.of();
        }
        return scores.entrySet().stream()
                .filter(entry -> entry.getValue() == highest)
                .map(Map.Entry::getKey)
                .toList();
    }

    private static QuizResultResponse toResponse(QuizResult result) {
        Map<QuizRole, Integer> scores = scoresOf(result.getAnswers());
        return new QuizResultResponse(
                result.getStudent().getNumberStudent(),
                scores,
                dominantRoles(scores),
                result.getAnswers().size(),
                result.getCompletedAt());
    }

    private Student findStudentOrThrow(String studentNumber) {
        Student student = studentRepository.findByNumberStudent(studentNumber);
        if (student == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Não existe nenhum estudante com o número " + studentNumber);
        }
        return student;
    }
}
