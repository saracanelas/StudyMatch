package com.studymatch.studymatch.dto;

import java.util.List;

/**
 * Body of POST /api/units/{id}/grades/import: the grades read from the teacher's CSV file, each with the line it
 * came from in the file, so errors can point to it.
 */
public record GradeImportRequest(List<Row> grades) {

    /** One grade of the file; {@code line} is its line in the CSV file (the header is line 1). */
    public record Row(Integer line, String numberStudent, Double grade) {}
}
