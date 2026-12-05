package com.studymatch.studymatch.dto;

import com.studymatch.studymatch.dto.RoleDistributionResponse.GroupSummary;

import java.util.List;

/**
 * Response of GET /api/units/{idUnit}/cold-start-distribution: the groups formed from the profiles of the initial
 * quiz. For the teacher and the administrator only, because it shows the profiles.
 * The groups use the same {@link GroupSummary} as the role distribution, so they are saved the same way: the
 * {@code role} of each member holds the profile that counted for them in the group (null without quiz), and
 * {@code preferenceRank} is always null.
 *
 * @param idUnit              the id of the curricular unit
 * @param numberOfStudents    how many students the unit has
 * @param groupSize           the number of students per group set by the teacher
 * @param numberOfGroups      how many groups were formed
 * @param studentsWithoutQuiz the numbers of the students who did not answer the quiz (they fill the places left)
 * @param groups              the groups formed, starting at group 1
 */
public record ColdStartDistributionResponse(
        Long idUnit,
        int numberOfStudents,
        int groupSize,
        int numberOfGroups,
        List<String> studentsWithoutQuiz,
        List<GroupSummary> groups
) {}
