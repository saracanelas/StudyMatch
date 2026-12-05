package com.studymatch.studymatch.model;

/**
 * How the groups of a curricular unit are formed. The teacher chooses it when creating the group configuration.
 */
public enum GroupFormationMode {

    /** By roles: the students rank the roles of the configuration and the groups are balanced by grade average. */
    ROLES,

    /**
     * Cold start: no roles; the groups are formed from the profiles of the initial quiz, as varied as
     * possible. Meant for students without grades, but always available: the teacher decides when to use it.
     */
    COLD_START
}
