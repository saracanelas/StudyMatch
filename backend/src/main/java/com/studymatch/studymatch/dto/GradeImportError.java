package com.studymatch.studymatch.dto;

/** A problem found in one line of a grades file. */
public record GradeImportError(int line, String message) {}
