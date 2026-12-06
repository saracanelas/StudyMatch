package com.studymatch.studymatch.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

/**
 * A student associated with a curricular unit.
 * Temporary: there is no Student entity yet, so the student is identified by their number.
 * The enrollment is for one academic year (issue #115): the same student can be enrolled in the unit again the next
 * year, and the groups of an assignment are formed only with the students of its year.
 * Removing a student from the unit does not delete the row: it becomes inactive (issue #83), so the
 * administrator can reactivate it.
 */
@Entity
@Table(name = "unit_enrollments",
        uniqueConstraints = @UniqueConstraint(columnNames = {"id_unit", "student_number", "academic_year"}))
public class UnitEnrollment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idEnrollment;

    @JsonIgnore
    @ManyToOne(optional = false)
    @JoinColumn(name = "id_unit", nullable = false)
    private CurricularUnit curricularUnit;

    @Column(name = "student_number", nullable = false, length = 20)
    private String studentNumber;

    // For example "2026/27"; see AcademicYears
    @Column(name = "academic_year", nullable = false, length = 7)
    private String academicYear;

    // False once the student is removed from the unit; inactive enrollments are only seen by the administrator.
    // The default makes the rows that existed before this column was added active
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean active = true;

    /**
     * Empty constructor required by JPA.
     */
    public UnitEnrollment() {}

    /**
     * Associates the student with the given unit in the given academic year.
     */
    public UnitEnrollment(CurricularUnit curricularUnit, String studentNumber, String academicYear) {
        this.curricularUnit = curricularUnit;
        this.studentNumber = studentNumber;
        this.academicYear = academicYear;
    }

    public Long getIdEnrollment() { return idEnrollment; }

    public CurricularUnit getCurricularUnit() { return curricularUnit; }

    public String getStudentNumber() { return studentNumber; }

    public String getAcademicYear() { return academicYear; }

    public boolean isActive() { return active; }

    /**
     * Marks the enrollment as active (true) or removed from the unit (false).
     */
    public void setActive(boolean active) { this.active = active; }
}
