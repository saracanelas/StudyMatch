package com.studymatch.studymatch.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Unit tests of {@link AcademicYears}: an academic year starts on 1 September (issue #115).
 */
class AcademicYearsTest {

    @Test
    @DisplayName("1 September starts a new academic year; 31 August still belongs to the previous one")
    void yearStartsInSeptember() {
        // The first day of classes of 2026/27
        assertEquals("2026/27", AcademicYears.of(LocalDate.of(2026, 9, 1)));
        // The last day before it is still 2025/26
        assertEquals("2025/26", AcademicYears.of(LocalDate.of(2026, 8, 31)));
        // January belongs to the year that started the September before
        assertEquals("2026/27", AcademicYears.of(LocalDate.of(2027, 1, 15)));
    }

    @Test
    @DisplayName("The second year is written with two digits, also across a century")
    void twoDigitEndYear() {
        // 2099/2100 is written "2099/00", and 2009/10 keeps the leading zero rule ("10")
        assertEquals("2099/00", AcademicYears.of(LocalDate.of(2099, 10, 1)));
        assertEquals("2009/10", AcademicYears.of(LocalDate.of(2009, 9, 1)));
    }

    @Test
    @DisplayName("previous gives the academic year before, and startYear the year it starts in")
    void previousYear() {
        // Last year of 2026/27 is 2025/26
        assertEquals("2025/26", AcademicYears.previous("2026/27"));
        // Across a century: before 2000/01 comes 1999/00
        assertEquals("1999/00", AcademicYears.previous("2000/01"));
        // The start year is the first four digits
        assertEquals(2026, AcademicYears.startYear("2026/27"));
    }

    @Test
    @DisplayName("current is the academic year of today")
    void currentYear() {
        // Same rule as of(), applied to today's date
        assertEquals(AcademicYears.of(LocalDate.now()), AcademicYears.current());
    }
}
