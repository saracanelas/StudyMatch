package com.studymatch.studymatch.dto;
import com.studymatch.studymatch.model.Student;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Data the client sends to create or update a student. It has no id nor grade average,
 * so the client cannot control them. The course is required and is sent as { "idCourse": 1 } (issue #106).
 * It has no @NotNull on purpose: the service checks it, so a missing course gets the Portuguese message
 * "Indique o curso do estudante" instead of the generic list of invalid fields.
 *{@code password}: required when creating; when editing, only updated if provided (null/empty keeps the current value).
 */
public record StudentRequest(
        @NotBlank @Size(max = 20) String numberStudent,
        @NotBlank @Size(max = 100) String nameStudent,
        @NotBlank @Email @Size(max = 100) String emailStudent,
        @Past LocalDate birthday,
        @NotNull @Min(Student.MIN_ENROLLMENT_YEAR) @Max(Student.MAX_ENROLLMENT_YEAR) Integer enrollmentYear,
        CourseReference course,
        @Size(max = 72) String password
) {

    /**
     * Course the student attends, identified only by its id.
     */
    public record CourseReference(Long idCourse) {}

    /** Sem password: serve para editar mantendo a atual. */
    public StudentRequest(String numberStudent, String nameStudent, String emailStudent, LocalDate birthday,
                          Integer enrollmentYear, CourseReference course) {
        this(numberStudent, nameStudent, emailStudent, birthday, enrollmentYear, course, null);
    }

    public StudentRequest(String numberStudent, String nameStudent, String emailStudent, Integer enrollmentYear) {
        this(numberStudent, nameStudent, emailStudent, null, enrollmentYear, null, null);
    }

    /**
     * Id of the course sent, or null if none was sent.
     */
    public Long idCourse() {
        return course == null ? null : course.idCourse();
    }

    @Override
    public String toString() {
        return "StudentRequest[numberStudent=" + numberStudent + ", nameStudent=" + nameStudent
                + ", emailStudent=" + emailStudent + ", birthday=" + birthday + ", enrollmentYear=" + enrollmentYear
                + ", course=" + course + ", password=" + (password == null ? "null" : "***") + "]";
    }
}