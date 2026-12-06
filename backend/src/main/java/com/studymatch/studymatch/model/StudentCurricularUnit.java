package com.studymatch.studymatch.model;

import com.studymatch.studymatch.service.AcademicYears;
import jakarta.persistence.*;

/**
 * Enrollment of a student in a curricular unit in one academic year, with the grade obtained (entity Student_CU
 * of the UML). A student is enrolled at most once in each unit per academic year; a student who takes the unit
 * again in another year gets a new enrollment, and the best of their grades in the unit is the one that counts.
 * The grade stays empty until it is registered.
 */
@Entity
@Table(name = "student_cu", uniqueConstraints = @UniqueConstraint(name = "uk_student_cu_year",
        columnNames = {"idStudent", "idUnit", "academicYear"}))
public class StudentCurricularUnit {

    /** Lowest grade accepted. */
    public static final double MIN_GRADE = 0.0;
    /** Highest grade accepted. */
    public static final double MAX_GRADE = 20.0;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idEnrollment;

    @ManyToOne(optional = false)
    @JoinColumn(name = "idStudent", nullable = false)
    private Student student;

    @ManyToOne(optional = false)
    @JoinColumn(name = "idUnit", nullable = false)
    private CurricularUnit curricularUnit;

    // Academic year of the enrollment, for example "2026/27"; see AcademicYears
    @Column(nullable = false, length = 7)
    private String academicYear;

    // Grade obtained in the unit, from 0 to 20; null while it has not been registered
    private Double cuGrade;


    /**
     * Empty constructor required by JPA.
     */
    public StudentCurricularUnit() {}

    /**
     * Enrolls the given student in the given curricular unit in the current academic year, without a grade.
     */
    public StudentCurricularUnit(Student student, CurricularUnit curricularUnit) {
        this(student, curricularUnit, AcademicYears.current());
    }

    /**
     * Enrolls the given student in the given curricular unit in the given academic year, without a grade.
     */
    public StudentCurricularUnit(Student student, CurricularUnit curricularUnit, String academicYear) {
        this.student = student;
        this.curricularUnit = curricularUnit;
        this.academicYear = academicYear;
    }


    /**
     * Returns true if the grade is between 0 and 20 (inclusive).
     */
    public static boolean isValidGrade(double grade) {
        return grade >= MIN_GRADE && grade <= MAX_GRADE;
    }

    /**
     * Returns the enrollment id.
     */
    public Long getIdEnrollment() {
        return idEnrollment;
    }

    /**
     * Returns the enrolled student.
     */
    public Student getStudent() {
        return student;
    }

    /**
     * Returns the curricular unit.
     */
    public CurricularUnit getCurricularUnit() {
        return curricularUnit;
    }

    /**
     * Returns the academic year of the enrollment, for example "2026/27".
     */
    public String getAcademicYear() {
        return academicYear;
    }

    /**
     * Returns the grade obtained, or null if it was not registered yet.
     */
    public Double getCuGrade() {
        return cuGrade;
    }

    /**
     * Registers or changes the grade (null clears it).
     */
    public void setCuGrade(Double cuGrade) {
        this.cuGrade = cuGrade;
    }
}
