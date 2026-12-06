package com.studymatch.studymatch.dto;

import java.util.List;

/**
 * Body of POST /api/students/import: the initial password shared by every imported student and the students,
 * each with the line it came from in the file, so errors can point to it.
 */
public record StudentImportRequest(String password, List<Row> students) {

    /** One student of the file; {@code line} is its line in the CSV file (the header is line 1). */
    public record Row(Integer line, StudentRequest student) {}
}