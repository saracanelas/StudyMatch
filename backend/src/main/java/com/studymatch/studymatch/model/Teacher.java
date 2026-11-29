package com.studymatch.studymatch.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A teacher registered in StudyMatch.
 * Each teacher has a name and a unique e-mail.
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
}