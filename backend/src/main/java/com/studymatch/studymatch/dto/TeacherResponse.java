package com.studymatch.studymatch.dto;

import com.studymatch.studymatch.model.Teacher;

/**
 * Teacher data returned to the client.
 */
public record TeacherResponse(Long idTeacher, String nameTeacher, String emailTeacher) {

    /**
     * Builds the response from a teacher entity.
     */
    public static TeacherResponse from(Teacher teacher) {
        return new TeacherResponse(teacher.getIdTeacher(), teacher.getNameTeacher(), teacher.getEmailTeacher());
    }
}