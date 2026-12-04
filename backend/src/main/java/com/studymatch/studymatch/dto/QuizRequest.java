package com.studymatch.studymatch.dto;

import com.studymatch.studymatch.model.QuizRole;

import java.util.List;

/**
 * Answers the client sends when a student finishes the quiz:
 * the profile of the option chosen in each question, in the order of the questions,
 * e.g. { "answers": ["ANALYTICAL", "LEADER", ...] }.
 */
public record QuizRequest(List<QuizRole> answers) {
}
