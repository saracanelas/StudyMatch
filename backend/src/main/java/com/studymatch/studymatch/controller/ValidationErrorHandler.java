package com.studymatch.studymatch.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * Turns invalid requests (bad bodies or bad values in the URL) into 400 responses with { "error": message },
 * the same format the controllers use, so the frontend can show what went wrong.
 */
@RestControllerAdvice
public class ValidationErrorHandler {

    /**
     * A field failed its @Valid constraints, e.g. a blank name or an e-mail with the wrong format.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleInvalidFields(MethodArgumentNotValidException e) {
        String fields = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getField)
                .distinct()
                .sorted()
                .collect(Collectors.joining(", "));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", "Dados inválidos nos campos: " + fields));
    }

    /**
     * The body is missing or is not valid JSON (e.g. text where a number is expected).
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableBody(HttpMessageNotReadableException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", "O pedido tem dados em falta ou num formato inválido"));
    }

    /**
     * A value in the URL has the wrong type, e.g. /api/courses/abc where the id must be a number.
     * Without this handler Spring answers 400 with an empty body, so the frontend has no message to show.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> handleWrongType() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", "O endereço pedido tem um valor inválido"));
    }
}
