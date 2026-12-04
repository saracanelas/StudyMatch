package com.studymatch.studymatch.dto;

import com.studymatch.studymatch.model.QuizRole;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Initial profile of a student, calculated from their quiz answers.
 *
 * @param numberStudent     student number
 * @param scores            how many questions were answered with each profile (every profile is present, 0 if never chosen)
 * @param dominantRoles     the profile(s) chosen most often; more than one when there is a tie
 * @param answeredQuestions number of questions answered
 * @param completedAt       when the quiz was last answered
 */
public record QuizResultResponse(
        String numberStudent,
        Map<QuizRole, Integer> scores,
        List<QuizRole> dominantRoles,
        int answeredQuestions,
        LocalDateTime completedAt
) {
}
