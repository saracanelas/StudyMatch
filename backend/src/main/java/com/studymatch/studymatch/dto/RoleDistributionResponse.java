package com.studymatch.studymatch.dto;

import java.util.List;

/**
 * Response of GET /api/assignments/{idAssignment}/role-distribution: how the students of a group assignment
 * were split by role and the groups formed from it. For the administrator only, because it shows the roles.
 *
 * @param idAssignment               the id of the group assignment
 * @param numberOfStudents           how many students the unit has
 * @param groupSize                  the number of students per group set by the teacher
 * @param numberOfGroups             how many groups were formed
 * @param studentsWithoutPreferences the numbers of the students who did not submit preferences
 *                                   (they still get a role: the one with most room left)
 * @param roles                      the students of each role, in the teacher's role order
 * @param groups                     the groups formed, starting at group 1
 */
public record RoleDistributionResponse(
        Long idAssignment,
        int numberOfStudents,
        int groupSize,
        int numberOfGroups,
        List<String> studentsWithoutPreferences,
        List<RoleSummary> roles,
        List<GroupSummary> groups
) {

    /**
     * The students placed in one role.
     *
     * @param role     the name of the role
     * @param capacity how many students the role can take: (times it appears in a group) x (number of groups)
     * @param students the students placed in the role, best average first. Students left over when the
     *                 students do not divide evenly by the group size have no role, so they are not here
     */
    public record RoleSummary(String role, int capacity, List<Member> students) {}

    /**
     * One group formed by the algorithm.
     *
     * @param groupNumber  the group number, starting at 1
     * @param gradeAverage the mean of the members' averages, rounded to two decimals. Safeguard only: members
     *                     without an average (not expected) are left out, and it is null if none has one
     * @param members      the members of the group, in the order they were placed
     */
    public record GroupSummary(int groupNumber, Double gradeAverage, List<Member> members) {}

    /**
     * A student in the distribution, with the role the algorithm gave them.
     * Used both in the list of each role and in the members of each group.
     * Only for the administrator: students must never see roles.
     *
     * @param studentNumber  the student number
     * @param nameStudent    the student's name; null only in the exceptional case of a missing Student record
     * @param gradeAverage   the student's grade average; null only in the exceptional, unexpected case of a
     *                       student without grades
     * @param role           the role given to the student; null for a student left over (issue #24), who joins
     *                       a group without a role, only to balance the averages
     * @param preferenceRank where that role was in the student's ranking (1 = first choice, 2 = second...),
     *                       or null if the student did not submit preferences or was left over
     */
    public record Member(String studentNumber, String nameStudent, Double gradeAverage,
                         String role, Integer preferenceRank) {}
}
