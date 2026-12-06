package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.GradeImportError;

import java.util.List;

/** A grades import was refused because of the lines it lists; no grade was changed. */
public class InvalidGradeImportException extends RuntimeException {

    private final transient List<GradeImportError> errors;

    public InvalidGradeImportException(List<GradeImportError> errors) {
        super("Nenhuma nota foi registada: corrija as linhas indicadas e volte a carregar o ficheiro.");
        this.errors = List.copyOf(errors);
    }

    /** The lines that cannot be imported, with the reason of each. */
    public List<GradeImportError> getErrors() {
        return errors;
    }
}
