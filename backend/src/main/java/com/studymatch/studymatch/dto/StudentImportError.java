package com.studymatch.studymatch.dto;

/** A problem found in one line of an import file. */
public record StudentImportError(int line, String message) {}