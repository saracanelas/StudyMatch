package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.QuizResultResponse;
import com.studymatch.studymatch.model.QuizRole;
import com.studymatch.studymatch.service.QuizService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class QuizControllerTest {

    private QuizService quizService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        quizService = Mockito.mock(QuizService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new QuizController(quizService))
                .setControllerAdvice(new ApiErrorHandler()).build();
    }

    private static QuizResultResponse leaderResult() {
        List<QuizRole> answers = Collections.nCopies(QuizService.QUESTION_COUNT, QuizRole.LEADER);
        var scores = QuizService.scoresOf(answers);
        return new QuizResultResponse("2024001", scores, QuizService.dominantRoles(scores),
                answers.size(), LocalDateTime.of(2026, 12, 4, 10, 0));
    }

    @Test
    @DisplayName("GET /quiz returns the initial profile of the student")
    void getResult() throws Exception {
        when(quizService.getResult("2024001")).thenReturn(Optional.of(leaderResult()));

        mockMvc.perform(get("/api/students/2024001/quiz"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dominantRoles[0]").value("LEADER"))
                .andExpect(jsonPath("$.scores.LEADER").value(18))
                .andExpect(jsonPath("$.scores.CREATIVE").value(0));
    }

    @Test
    @DisplayName("GET /quiz returns 204 without a body when the student has not answered yet")
    void getResultNotAnswered() throws Exception {
        when(quizService.getResult("2024001")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/students/2024001/quiz"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
    }

    @Test
    @DisplayName("GET /quiz returns 404 with the message for an unknown student")
    void getResultUnknownStudent() throws Exception {
        when(quizService.getResult("999")).thenThrow(
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Não existe nenhum estudante com o número 999"));

        mockMvc.perform(get("/api/students/999/quiz"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Não existe nenhum estudante com o número 999"));
    }

    @Test
    @DisplayName("PUT /quiz saves the answers and returns the initial profile")
    void submit() throws Exception {
        when(quizService.submit(eq("2024001"), any())).thenReturn(leaderResult());

        mockMvc.perform(put("/api/students/2024001/quiz")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":[\"LEADER\",\"CREATIVE\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dominantRoles[0]").value("LEADER"));
    }

    @Test
    @DisplayName("PUT /quiz with an unknown profile returns 400")
    void submitUnknownRole() throws Exception {
        mockMvc.perform(put("/api/students/2024001/quiz")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":[\"WIZARD\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }
}
