package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.QuizRequest;
import com.studymatch.studymatch.dto.QuizResultResponse;
import com.studymatch.studymatch.service.QuizService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Cold-start quiz of a student. Errors are turned into { "error": message } by ApiErrorHandler.
 */
@RestController
@RequestMapping("/api/students/{studentNumber}/quiz")
@PreAuthorize("@access.isOwnStudentNumber(#studentNumber)")
public class QuizController {

    private final QuizService quizService;

    /**
     * Receives the service that stores the answers and calculates the initial profile.
     */
    public QuizController(QuizService quizService) {
        this.quizService = quizService;
    }

    /**
     * GET /api/students/{studentNumber}/quiz - initial profile of the student;
     * 204 (no body) if they have not answered yet and 404 if the student does not exist.
     */
    @GetMapping
    public ResponseEntity<QuizResultResponse> getResult(@PathVariable String studentNumber) {
        return quizService.getResult(studentNumber)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /**
     * PUT /api/students/{studentNumber}/quiz - saves the answers, e.g. { "answers": ["LEADER", ...] },
     * replacing earlier ones, and returns the initial profile. 400 if not every question was answered.
     */
    @PutMapping
    public QuizResultResponse submit(@PathVariable String studentNumber, @RequestBody QuizRequest request) {
        return quizService.submit(studentNumber, request.answers());
    }
}
