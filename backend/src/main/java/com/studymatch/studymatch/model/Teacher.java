package com.studymatch.studymatch.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.ArrayList;
import java.util.List;

/**
 * A teacher registered in StudyMatch.
 * Each teacher has a name, a unique e-mail and the curricular units they teach.
 */
@Entity
@Table(name = "teachers")
public class Teacher {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idTeacher;

    @NotBlank
    @Size(max = 100)
    @Column(nullable = false, length = 100)
    private String nameTeacher;

    @NotBlank
    @Email
    @Size(max = 100)
    @Column(nullable = false, unique = true, length = 100)
    private String emailTeacher;

    @JsonIgnore
    @Column(length = 100)
    private String passwordTeacher;

    // Curricular units taught by the teacher (a unit can have several teachers)
    @ManyToMany
    @JoinTable(
            name = "teacher_unit",
            joinColumns = @JoinColumn(name = "idTeacher"),
            inverseJoinColumns = @JoinColumn(name = "idUnit")
    )
    private List<CurricularUnit> curricularUnits = new ArrayList<>();

    // False when the administrator deactivates the teacher: they can no longer log in or use the system.
    // The default keeps the teachers created before this column existed active
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean active = true;


    /**
     * Empty constructor required by JPA.
     */
    public Teacher() {}

    /**
     * Creates a teacher with the given id, name and e-mail.
     */
    public Teacher(Long idTeacher, String nameTeacher, String emailTeacher) {
        this.idTeacher = idTeacher;
        this.nameTeacher = nameTeacher;
        this.emailTeacher = emailTeacher;
    }


    /**
     * Returns the teacher id.
     */
    public Long getIdTeacher() {
        return idTeacher;
    }

    /**
     * Returns the teacher name.
     */
    public String getNameTeacher() {
        return nameTeacher;
    }

    /**
     * Returns the teacher e-mail.
     */
    public String getEmailTeacher() {
        return emailTeacher;
    }

    @JsonIgnore
    public String getPasswordTeacher() { 
        return passwordTeacher; 
    }

    /**
     * Returns the curricular units taught by this teacher.
     */
    public List<CurricularUnit> getCurricularUnits() {
        return curricularUnits;
    }

    /**
     * Changes the teacher name.
     */
    public void setNameTeacher(String nameTeacher) {
        this.nameTeacher = nameTeacher;
    }

    /**
     * Changes the teacher e-mail.
     */
    public void setEmailTeacher(String emailTeacher) {
        this.emailTeacher = emailTeacher;
    }

    public void setPasswordTeacher(String passwordTeacher) {
        this.passwordTeacher = passwordTeacher;
    }

    /**
     * Returns true if the teacher is active, i.e. can log in and use the system.
     */
    public boolean isActive() {
        return active;
    }

    /**
     * Activates (true) or deactivates (false) the teacher.
     */
    public void setActive(boolean active) {
        this.active = active;
    }
}