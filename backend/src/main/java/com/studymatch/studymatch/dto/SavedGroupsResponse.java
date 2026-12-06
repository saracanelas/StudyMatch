package com.studymatch.studymatch.dto;

import com.studymatch.studymatch.dto.RoleDistributionResponse.Member;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Response of GET/POST /api/assignments/{idAssignment}/groups: the groups saved for a group assignment.
 * For the teacher and the administrator only, because it shows the roles.
 *
 * @param idAssignment the id of the group assignment
 * @param savedAt when the groups were saved; null if they were not saved yet
 * @param groups  the saved groups, group 1 first; empty if they were not saved yet
 */
public record SavedGroupsResponse(Long idAssignment, LocalDateTime savedAt, List<SavedGroup> groups) {

    /**
     * One saved group.
     *
     * @param groupNumber  the group number, starting at 1
     * @param gradeAverage the mean of the active members' averages, from the averages saved with the groups
     * @param members      the active members in the order they were placed; role and preferenceRank are null for a
     *                     student left over, who has no role
     */
    public record SavedGroup(int groupNumber, Double gradeAverage, List<Member> members) {}
}
