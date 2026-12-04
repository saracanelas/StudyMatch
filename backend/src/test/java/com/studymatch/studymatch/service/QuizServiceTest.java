package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.QuizResultResponse;
import com.studymatch.studymatch.model.QuizResult;
import com.studymatch.studymatch.model.QuizRole;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.repository.QuizResultRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class QuizServiceTest {

    private Student student;
    private QuizResultRepository quizResultRepository;
    private StudentRepository studentRepository;
    private QuizService service;

    @BeforeEach
    void setUp() {
        student = new Student(1L, "2024001", "Ana", "ana@x.pt", 2024);
        quizResultRepository = Mockito.mock(QuizResultRepository.class);
        studentRepository = Mockito.mock(StudentRepository.class);
        service = new QuizService(quizResultRepository, studentRepository);
        when(studentRepository.findByNumberStudent("2024001")).thenReturn(student);
        when(quizResultRepository.save(any(QuizResult.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    /** 18 answers: `count` of `role` and the rest EXECUTOR. */
    private static List<QuizRole> answersWith(QuizRole role, int count) {
        List<QuizRole> answers = new ArrayList<>(Collections.nCopies(count, role));
        answers.addAll(Collections.nCopies(QuizService.QUESTION_COUNT - count, QuizRole.EXECUTOR));
        return answers;
    }

    @Test
    @DisplayName("scoresOf counts the answers of each profile and shows 0 for profiles never chosen")
    void scoresCountAnswers() {
        Map<QuizRole, Integer> scores = QuizService.scoresOf(List.of(QuizRole.LEADER, QuizRole.LEADER, QuizRole.CREATIVE));

        assertEquals(2, scores.get(QuizRole.LEADER));
        assertEquals(1, scores.get(QuizRole.CREATIVE));
        assertEquals(0, scores.get(QuizRole.ANALYTICAL));
        assertEquals(QuizRole.values().length, scores.size());
    }

    @Test
    @DisplayName("The dominant profile is the one chosen most often")
    void dominantRole() {
        assertEquals(List.of(QuizRole.LEADER), QuizService.dominantRoles(QuizService.scoresOf(answersWith(QuizRole.LEADER, 10))));
    }

    @Test
    @DisplayName("Tied profiles are all dominant")
    void tiedDominantRoles() {
        List<QuizRole> dominant = QuizService.dominantRoles(QuizService.scoresOf(answersWith(QuizRole.ANALYTICAL, 9)));

        assertEquals(List.of(QuizRole.ANALYTICAL, QuizRole.EXECUTOR), dominant);
    }

    @Test
    @DisplayName("Without answers there is no dominant profile")
    void noAnswersNoDominant() {
        assertEquals(List.of(), QuizService.dominantRoles(QuizService.scoresOf(List.of())));
    }

    @Test
    @DisplayName("submit saves a new result and returns the initial profile")
    void submitNewResult() {
        when(quizResultRepository.findByStudent_IdStudent(1L)).thenReturn(Optional.empty());

        QuizResultResponse result = service.submit("2024001", answersWith(QuizRole.CREATIVE, 12));

        verify(quizResultRepository).save(any(QuizResult.class));
        assertEquals("2024001", result.numberStudent());
        assertEquals(12, result.scores().get(QuizRole.CREATIVE));
        assertEquals(List.of(QuizRole.CREATIVE), result.dominantRoles());
        assertEquals(QuizService.QUESTION_COUNT, result.answeredQuestions());
        assertNotNull(result.completedAt());
    }

    @Test
    @DisplayName("Answering again replaces the previous answers")
    void submitReplacesPreviousAnswers() {
        QuizResult existing = new QuizResult(student, answersWith(QuizRole.CREATIVE, 12));
        when(quizResultRepository.findByStudent_IdStudent(1L)).thenReturn(Optional.of(existing));

        QuizResultResponse result = service.submit("2024001", answersWith(QuizRole.LEADER, 12));

        assertEquals(List.of(QuizRole.LEADER), result.dominantRoles());
        assertEquals(0, result.scores().get(QuizRole.CREATIVE));
        assertEquals(QuizService.QUESTION_COUNT, existing.getAnswers().size());
    }

    @Test
    @DisplayName("submit fails with 400 when not every question is answered")
    void incompleteAnswersAre400() {
        List<QuizRole> withNull = new ArrayList<>(answersWith(QuizRole.LEADER, 17));
        withNull.set(0, null);

        for (List<QuizRole> answers : List.of(List.<QuizRole>of(), answersWith(QuizRole.LEADER, 17).subList(0, 17), withNull)) {
            ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.submit("2024001", answers));
            assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        }
        assertThrows(ResponseStatusException.class, () -> service.submit("2024001", null));
        verify(quizResultRepository, never()).save(any());
    }

    @Test
    @DisplayName("getResult returns the saved profile")
    void getResult() {
        when(quizResultRepository.findByStudent_IdStudent(1L))
                .thenReturn(Optional.of(new QuizResult(student, answersWith(QuizRole.ORGANIZER, 10))));

        assertEquals(List.of(QuizRole.ORGANIZER), service.getResult("2024001").orElseThrow().dominantRoles());
    }

    @Test
    @DisplayName("getResult is empty when the student has not answered the quiz")
    void noResultIsEmpty() {
        when(quizResultRepository.findByStudent_IdStudent(1L)).thenReturn(Optional.empty());

        assertTrue(service.getResult("2024001").isEmpty());
    }

    @Test
    @DisplayName("An unknown student number fails with 404")
    void unknownStudentIs404() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.submit("999", answersWith(QuizRole.LEADER, 10)));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());

        e = assertThrows(ResponseStatusException.class, () -> service.getResult("999"));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }
}
