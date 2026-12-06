package com.studymatch.studymatch.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * A group assignment ("trabalho") of a curricular unit in one academic year, for example "Projeto 1" of ES in
 * 2026/27 (issue #115). The group configuration, the role preferences and the groups belong to the assignment,
 * so one unit can have several assignments with different groups in the same year, and new ones every year
 * without deleting the old ones.
 */
@Entity
@Table(name = "group_assignments",
        uniqueConstraints = @UniqueConstraint(columnNames = {"id_unit", "academic_year", "name"}))
public class GroupAssignment {

    /** Longest name accepted, so the notifications that quote it still fit. */
    public static final int MAX_NAME_LENGTH = 60;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idAssignment;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_unit", nullable = false)
    private CurricularUnit curricularUnit;

    // For example "2026/27"; see AcademicYears
    @Column(name = "academic_year", nullable = false, length = 7)
    private String academicYear;

    @Column(nullable = false, length = MAX_NAME_LENGTH)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AssignmentStatus status = AssignmentStatus.OPEN;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    // The teacher who created it; null only for data created without a teacher (e.g. tests)
    @ManyToOne
    @JoinColumn(name = "created_by")
    private Teacher createdBy;

    /**
     * Empty constructor required by JPA.
     */
    public GroupAssignment() {}

    /**
     * Creates an open assignment of the unit in the given academic year.
     */
    public GroupAssignment(CurricularUnit curricularUnit, String academicYear, String name, Teacher createdBy) {
        this.curricularUnit = curricularUnit;
        this.academicYear = academicYear;
        this.name = name;
        this.createdBy = createdBy;
        this.createdAt = LocalDateTime.now();
    }

    public Long getIdAssignment() { return idAssignment; }

    public CurricularUnit getCurricularUnit() { return curricularUnit; }

    public String getAcademicYear() { return academicYear; }

    public String getName() { return name; }

    /** The status as it was saved; see {@link #statusIn(String)} for the one shown. */
    public AssignmentStatus getStatus() { return status; }

    public LocalDateTime getCreatedAt() { return createdAt; }

    public Teacher getCreatedBy() { return createdBy; }

    public void setName(String name) { this.name = name; }

    public void setStatus(AssignmentStatus status) { this.status = status; }

    /**
     * The status shown when {@code currentAcademicYear} is the current year: an assignment of another academic
     * year is always archived, even if nobody archived it.
     */
    public AssignmentStatus statusIn(String currentAcademicYear) {
        return academicYear.equals(currentAcademicYear) ? status : AssignmentStatus.ARCHIVED;
    }

    /** True if the assignment is read only in the given current academic year. */
    public boolean isArchivedIn(String currentAcademicYear) {
        return statusIn(currentAcademicYear) == AssignmentStatus.ARCHIVED;
    }

    /** "Projeto 1" (ES - Engenharia de Software), used in the messages. */
    public String describe() {
        return "\"" + name + "\" da UC " + curricularUnit.getCodeUnit() + " - " + curricularUnit.getNameUnit();
    }
}
