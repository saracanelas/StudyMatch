package com.studymatch.studymatch.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Group setup of a group assignment (issue #115): how the groups are formed, how many students each group has and the role of
 * each member. In {@link GroupFormationMode#ROLES} mode the list of roles has one entry per member, so its size
 * always equals the number of students; in {@link GroupFormationMode#COLD_START} mode it is empty.
 * It is final once created: there are no setters, it can only be deleted (by the administrator or the teacher of the unit).
 * The preferences of the students ({@link RolePreference}) belong to it.
 */
@Entity
@Table(name = "group_configurations")
public class GroupConfiguration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idConfiguration;

    // One configuration per assignment
    @JsonIgnore
    @OneToOne(optional = false)
    @JoinColumn(name = "id_assignment", nullable = false, unique = true)
    private GroupAssignment assignment;

    // Configurations created before group formation had no mode: the default keeps them in ROLES mode
    @Enumerated(EnumType.STRING)
    @Column(name = "formation_mode", nullable = false, columnDefinition = "varchar(20) default 'ROLES'")
    private GroupFormationMode mode = GroupFormationMode.ROLES;

    @Column(nullable = false)
    private int numberOfStudents;

    // Stored in table group_configuration_roles, keeping the order of the members
    @ElementCollection
    @CollectionTable(name = "group_configuration_roles",
            joinColumns = @JoinColumn(name = "id_configuration"))
    @OrderColumn(name = "member_position")
    @Column(name = "role_name", nullable = false, length = 50)
    private List<String> roles = new ArrayList<>();

    /**
     * Empty constructor required by JPA.
     */
    public GroupConfiguration() {}

    /**
     * Creates a configuration in ROLES mode for the given assignment with the number of students and the role of
     * each member.
     */
    public GroupConfiguration(GroupAssignment assignment, int numberOfStudents, List<String> roles) {
        this.assignment = assignment;
        this.numberOfStudents = numberOfStudents;
        this.roles = new ArrayList<>(roles);
    }

    /**
     * Creates a configuration in COLD_START mode: only the number of students per group, without roles.
     */
    public static GroupConfiguration coldStart(GroupAssignment assignment, int numberOfStudents) {
        GroupConfiguration configuration = new GroupConfiguration(assignment, numberOfStudents, List.of());
        configuration.mode = GroupFormationMode.COLD_START;
        return configuration;
    }

    public Long getIdConfiguration() { return idConfiguration; }

    public GroupFormationMode getMode() { return mode; }

    /**
     * Returns true if the groups are formed from the quiz profiles instead of roles.
     */
    @JsonIgnore
    public boolean isColdStart() { return mode == GroupFormationMode.COLD_START; }

    public GroupAssignment getAssignment() { return assignment; }

    /** The unit of the assignment. */
    @JsonIgnore
    public CurricularUnit getCurricularUnit() { return assignment == null ? null : assignment.getCurricularUnit(); }

    /**
     * Returns the id of the assignment, so the JSON shows which assignment this belongs to.
     */
    public Long getIdAssignment() { return assignment == null ? null : assignment.getIdAssignment(); }

    /**
     * Returns the id of the curricular unit of the assignment.
     */
    public Long getIdUnit() { return getCurricularUnit() == null ? null : getCurricularUnit().getIdUnit(); }

    public int getNumberOfStudents() { return numberOfStudents; }

    public List<String> getRoles() { return roles; }
}
