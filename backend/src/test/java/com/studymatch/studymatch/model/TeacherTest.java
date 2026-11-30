package com.studymatch.studymatch.model;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class TeacherTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void init() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void close() { factory.close(); }

    private static Teacher valid() {
        return new Teacher(null, "Rui Silva", "rui.silva@studymatch.pt");
    }

    @Test
    @DisplayName("Valid teacher has no violations")
    void validTeacher() {
        assertTrue(validator.validate(valid()).isEmpty());
    }

    @Test
    @DisplayName("Blank or too long name is invalid")
    void nameRules() {
        Teacher t = valid();
        t.setNameTeacher(" ");
        assertFalse(validator.validate(t).isEmpty());
        t.setNameTeacher(null);
        assertFalse(validator.validate(t).isEmpty());
        t.setNameTeacher("N".repeat(100));
        assertTrue(validator.validate(t).isEmpty());
        t.setNameTeacher("N".repeat(101));
        assertFalse(validator.validate(t).isEmpty());
    }

    @Test
    @DisplayName("E-mail must be present and well formed")
    void emailRules() {
        Teacher t = valid();
        t.setEmailTeacher("not-an-email");
        assertFalse(validator.validate(t).isEmpty());
        t.setEmailTeacher("");
        assertFalse(validator.validate(t).isEmpty());
        t.setEmailTeacher(null);
        assertFalse(validator.validate(t).isEmpty());
    }

    @Test
    @DisplayName("Getters and setters work")
    void gettersAndSetters() {
        Teacher t = new Teacher(7L, "Old", "old@x.pt");
        t.setNameTeacher("New");
        t.setEmailTeacher("new@x.pt");

        assertEquals(7L, t.getIdTeacher());
        assertEquals("New", t.getNameTeacher());
        assertEquals("new@x.pt", t.getEmailTeacher());
    }

        @Test
    @DisplayName("A new teacher teaches no curricular units, and units can be added and removed")
    void unitsStartEmpty() {
        Teacher t = valid();
        assertTrue(t.getCurricularUnits().isEmpty());

        CurricularUnit unit = new CurricularUnit(1L, "SQ", "Software Quality");
        t.getCurricularUnits().add(unit);
        assertEquals(List.of(unit), t.getCurricularUnits());
        t.getCurricularUnits().remove(unit);
        assertTrue(t.getCurricularUnits().isEmpty());
    }
}
