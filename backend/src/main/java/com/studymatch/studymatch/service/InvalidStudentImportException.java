package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.StudentImportError;

import java.util.List;

/** An import was refused because of the lines it lists; nothing was created. */
public class InvalidStudentImportException extends RuntimeException {

    private final List<StudentImportError> errors;

    public InvalidStudentImportException(List<StudentImportError> errors) {
        super("Nenhum estudante foi criado: corrija as linhas indicadas e volte a carregar o ficheiro.");
        this.errors = List.copyOf(errors);
    }

    /** The lines that cannot be imported, with the reason of each. */
    public List<StudentImportError> getErrors() {
        return errors;
    }
}