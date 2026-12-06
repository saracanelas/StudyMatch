package com.studymatch.studymatch.dto;

import java.util.List;

/**
 * Response of GET /api/assignments/{idAssignment}/groups/students/{studentNumber}: the group of a student, as the student
 * sees it. It has no role, preference rank or grade average on purpose: roles are only used to form balanced
 * groups and must never reach a student, not even by mistake.
 *
 * @param idAssignment the id of the group assignment
 * @param groupNumber the number of the student's group
 * @param members     every member of the group, the student included
 */
public record StudentGroupResponse(Long idAssignment, int groupNumber, List<Colleague> members) {

    /**
     * A member of the group: only who they are.
     *
     * @param studentNumber the student number
     * @param nameStudent   the student's name; null only if the Student record is missing
     */
    public record Colleague(String studentNumber, String nameStudent) {}
}
