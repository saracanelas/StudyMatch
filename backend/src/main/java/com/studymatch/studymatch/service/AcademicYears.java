package com.studymatch.studymatch.service;

import java.time.LocalDate;

/**
 * Academic years, written like "2026/27" (issue #115). A new academic year starts on 1 September, so on
 * 31 August 2027 it is still "2026/27" and on 1 September 2027 it is "2027/28".
 */
public final class AcademicYears {

    /** Month in which a new academic year starts (September). */
    static final int FIRST_MONTH = 9;

    private AcademicYears() {}

    /** The academic year of today. */
    public static String current() {
        return of(LocalDate.now());
    }

    /** The academic year a date belongs to. */
    public static String of(LocalDate date) {
        int startYear = date.getMonthValue() >= FIRST_MONTH ? date.getYear() : date.getYear() - 1;
        return format(startYear);
    }

    /** The academic year before the given one: "2026/27" gives "2025/26". */
    public static String previous(String academicYear) {
        return format(startYear(academicYear) - 1);
    }

    /** The year in which the academic year starts: "2026/27" gives 2026. */
    static int startYear(String academicYear) {
        return Integer.parseInt(academicYear.substring(0, 4));
    }

    private static String format(int startYear) {
        return String.format("%d/%02d", startYear, (startYear + 1) % 100);
    }
}
