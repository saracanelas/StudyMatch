package com.studymatch.studymatch.dto;

import com.studymatch.studymatch.model.Teacher;

import java.util.List;

/**
 * Teacher data returned to the client, including the curricular units they teach and whether they are active.
 */
public record TeacherResponse(Long idTeacher, String nameTeacher, String emailTeacher,
                              List<CurricularUnitResponse> curricularUnits, boolean active) {

    /**
     * Response of an active teacher with the given units (always active = true).
     * Only used by the tests: the application builds responses with {@link #from(Teacher)}.
     */
    public TeacherResponse(Long idTeacher, String nameTeacher, String emailTeacher,
                           List<CurricularUnitResponse> curricularUnits) {
        this(idTeacher, nameTeacher, emailTeacher, curricularUnits, true);
    }

    /**
     * Response of an active teacher without curricular units (always active = true).
     * Only used by the tests: the application builds responses with {@link #from(Teacher)}.
     */
    public TeacherResponse(Long idTeacher, String nameTeacher, String emailTeacher) {
        this(idTeacher, nameTeacher, emailTeacher, List.of());
    }

    /**
     * Builds the response from a teacher entity. Must run inside a transaction, as the units are loaded lazily.
     */
    public static TeacherResponse from(Teacher teacher) {
        return new TeacherResponse(
                teacher.getIdTeacher(),
                teacher.getNameTeacher(),
                teacher.getEmailTeacher(),
                teacher.getCurricularUnits().stream().map(CurricularUnitResponse::from).toList(),
                teacher.isActive()
        );
    }
}
