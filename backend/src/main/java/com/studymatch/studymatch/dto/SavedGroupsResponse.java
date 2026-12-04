package com.studymatch.studymatch.dto;

import com.studymatch.studymatch.dto.RoleDistributionResponse.Member;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Response of GET/POST /api/units/{idUnit}/groups: the groups saved for a curricular unit.
 * For the teacher and the administrator only, because it shows the roles.
 *
 * @param idUnit  the id of the curricular unit
 * @param savedAt when the groups were saved; null if they were not saved yet
 * @param groups  the saved groups, group 1 first; empty if they were not saved yet
 */
public record SavedGroupsResponse(Long idUnit, LocalDateTime savedAt, List<SavedGroup> groups) {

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
