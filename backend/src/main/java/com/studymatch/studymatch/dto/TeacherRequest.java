package com.studymatch.studymatch.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Data the client sends to create (POST) or update (PUT) a teacher. It has no id, so the client cannot control it.
 * {@code unitIds} is optional and is saved in the same transaction as the name and e-mail:
 * <ul>
 *     <li>on create, the teacher starts teaching these units (none when it is null);</li>
 *     <li>on update, the units taught are replaced by these ones (left as they are when it is null).</li>
 * </ul>
 */
public record TeacherRequest(
        @NotBlank @Size(max = 100) String nameTeacher,
        @NotBlank @Email @Size(max = 100) String emailTeacher,
        List<Long> unitIds,
        @Size(max = 72) String password
) {

    public TeacherRequest(String nameTeacher, String emailTeacher, List<Long> unitIds) {
        this(nameTeacher, emailTeacher, unitIds, null);
    }

    public TeacherRequest(String nameTeacher, String emailTeacher) {
        this(nameTeacher, emailTeacher, null, null);
    }

    @Override
    public String toString() {
        return "TeacherRequest[nameTeacher=" + nameTeacher + ", emailTeacher=" + emailTeacher
                + ", unitIds=" + unitIds + ", password=" + (password == null ? "null" : "***") + "]";
    }
}
