package com.studymatch.studymatch.model;

/**
 * Where a group assignment is in its life (issue #115):
 * <ul>
 *     <li>{@link #OPEN}: created; the teacher configures it and the students submit their preferences;</li>
 *     <li>{@link #GROUPS_FORMED}: the groups were saved (deleting them makes it {@link #OPEN} again);</li>
 *     <li>{@link #ARCHIVED}: finished and read only. An assignment of a past academic year counts as archived too.</li>
 * </ul>
 */
public enum AssignmentStatus {
    OPEN,
    GROUPS_FORMED,
    ARCHIVED
}
