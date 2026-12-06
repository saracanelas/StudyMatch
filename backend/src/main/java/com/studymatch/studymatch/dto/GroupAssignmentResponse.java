package com.studymatch.studymatch.dto;

import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.GroupFormationMode;

import java.time.LocalDateTime;

/**
 * A group assignment as the client sees it (issue #115).
 *
 * @param status         the status shown: an assignment of a past academic year is always ARCHIVED
 * @param createdBy      the name of the teacher who created it (null if unknown)
 * @param mode           how the groups are formed, or null while it has no configuration
 * @param groupSize      students per group, or null while it has no configuration
 * @param numberOfGroups how many groups were saved (0 while they were not formed)
 */
public record GroupAssignmentResponse(Long idAssignment, Long idUnit, String codeUnit, String nameUnit,
                                      String academicYear, String name, AssignmentStatus status,
                                      LocalDateTime createdAt, String createdBy, GroupFormationMode mode,
                                      Integer groupSize, long numberOfGroups) {}
