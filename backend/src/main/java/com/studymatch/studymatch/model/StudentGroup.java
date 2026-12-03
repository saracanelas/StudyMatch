package com.studymatch.studymatch.model;

import jakarta.persistence.*;

/**
 * A student in a saved {@link Group}, with the role the algorithm gave them (issue #55).
 * Roles are only used to form balanced groups: they must never be shown to students.
 */
@Entity
@Table(name = "student_groups",
        uniqueConstraints = @UniqueConstraint(columnNames = {"id_group", "student_number"}))
public class StudentGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idStudentGroup;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_group", nullable = false)
    private Group group;

    // Order in which the member was placed in the group, starting at 0
    @Column(nullable = false)
    private int memberPosition;

    // Temporary, like the enrollments: the student is identified by their number
    @Column(name = "student_number", nullable = false, length = 20)
    private String studentNumber;

    // The student's average when the groups were saved
    private Double gradeAverage;

    // Null for a student left over (issue #24), who joins a group without a role
    @Column(length = 50)
    private String role;

    // Where the role was in the student's ranking (1 = first choice); null without preferences or without a role
    private Integer preferenceRank;

    /**
     * Empty constructor required by JPA.
     */
    public StudentGroup() {}

    /**
     * Places a student in the group; used by {@link Group#addMember}.
     */
    StudentGroup(Group group, int memberPosition, String studentNumber, Double gradeAverage,
                 String role, Integer preferenceRank) {
        this.group = group;
        this.memberPosition = memberPosition;
        this.studentNumber = studentNumber;
        this.gradeAverage = gradeAverage;
        this.role = role;
        this.preferenceRank = preferenceRank;
    }

    public Long getIdStudentGroup() { return idStudentGroup; }

    public Group getGroup() { return group; }

    public int getMemberPosition() { return memberPosition; }

    public String getStudentNumber() { return studentNumber; }

    public Double getGradeAverage() { return gradeAverage; }

    public String getRole() { return role; }

    public Integer getPreferenceRank() { return preferenceRank; }
}
