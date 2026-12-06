package com.studymatch.studymatch.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A group formed for a group assignment and saved as the final result of the distribution (issues #55, #115).
 * Its members, with the role each one got, are {@link StudentGroup} rows, removed together with the group.
 * The table is called unit_groups because GROUPS is a reserved word in MySQL 8.
 */
@Entity
@Table(name = "unit_groups",
        uniqueConstraints = @UniqueConstraint(columnNames = {"id_assignment", "group_number"}))
public class Group {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idGroup;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_assignment", nullable = false)
    private GroupAssignment assignment;

    // 1, 2, 3... in the order the algorithm returned the groups
    @Column(name = "group_number", nullable = false)
    private int groupNumber;

    // The mean of the members' averages when the groups were saved, rounded to two decimals (null if none had one).
    // Kept as a record of the moment of saving: the responses recalculate it with the active members (issue #83)
    private Double gradeAverage;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "group", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("memberPosition")
    private List<StudentGroup> members = new ArrayList<>();

    /**
     * Empty constructor required by JPA.
     */
    public Group() {}

    /**
     * Creates group number {@code groupNumber} of the given assignment, still without members.
     */
    public Group(GroupAssignment assignment, int groupNumber, Double gradeAverage) {
        this.assignment = assignment;
        this.groupNumber = groupNumber;
        this.gradeAverage = gradeAverage;
        this.createdAt = LocalDateTime.now();
    }

    /**
     * Adds a member at the end of the group. The role and the preference rank are null for a student left
     * over (issue #24), who joins the group without a role.
     */
    public void addMember(String studentNumber, Double gradeAverage, String role, Integer preferenceRank) {
        members.add(new StudentGroup(this, members.size(), studentNumber, gradeAverage, role, preferenceRank));
    }

    public Long getIdGroup() { return idGroup; }

    public GroupAssignment getAssignment() { return assignment; }

    /** The unit of the assignment. */
    public CurricularUnit getCurricularUnit() { return assignment.getCurricularUnit(); }

    public int getGroupNumber() { return groupNumber; }

    public Double getGradeAverage() { return gradeAverage; }

    public LocalDateTime getCreatedAt() { return createdAt; }

    public List<StudentGroup> getMembers() { return members; }
}
