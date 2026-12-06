package com.studymatch.studymatch.service;

import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentCurricularUnit;
import com.studymatch.studymatch.repository.StudentCurricularUnitRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps the students' grade average up to date.
 *
 * The average is weighted by the ECTS of each curricular unit:
 * sum(grade x ECTS) / sum(ECTS), counting only the units that already have a grade,
 * rounded to two decimal places. A student without grades has no average (null).
 * A student who took a unit in more than one academic year counts it once, with the best grade.
 */
@Service
public class GradeAverageService {

    private final StudentCurricularUnitRepository enrollmentRepository;

    /**
     * Receives the repository used to read the students' enrollments.
     */
    public GradeAverageService(StudentCurricularUnitRepository enrollmentRepository) {
        this.enrollmentRepository = enrollmentRepository;
    }

    /**
     * Keeps one enrollment per curricular unit: the one with the best grade. A unit with no grade in any year keeps
     * its most recent enrollment (no grade). The order of the units is the order in which they first appear.
     */
    public static List<StudentCurricularUnit> bestPerUnit(List<StudentCurricularUnit> enrollments) {
        Map<Object, StudentCurricularUnit> best = new LinkedHashMap<>();
        for (StudentCurricularUnit enrollment : enrollments) {
            // The unit's id; a unit not saved yet (no id) is only the same as itself
            CurricularUnit unit = enrollment.getCurricularUnit();
            Object key = unit.getIdUnit() != null ? unit.getIdUnit() : unit;
            best.merge(key, enrollment,
                    (kept, other) -> BEST_FIRST.compare(kept, other) <= 0 ? kept : other);
        }
        return new ArrayList<>(best.values());
    }

    /** The higher grade first (no grade last); with the same grade, the more recent academic year first. */
    private static final Comparator<StudentCurricularUnit> BEST_FIRST = Comparator
            .comparing(StudentCurricularUnit::getCuGrade, Comparator.nullsFirst(Comparator.<Double>naturalOrder()))
            .thenComparing(StudentCurricularUnit::getAcademicYear, Comparator.nullsFirst(Comparator.<String>naturalOrder()))
            .reversed();

    /**
     * Returns the ECTS-weighted average of the graded enrollments, or null if none has a grade.
     * Each unit counts once, with its best grade.
     */
    public static Double weightedAverage(List<StudentCurricularUnit> enrollments) {
        double weightedSum = 0;
        int totalEcts = 0;
        for (StudentCurricularUnit enrollment : bestPerUnit(enrollments)) {
            if (enrollment.getCuGrade() == null) {
                continue;
            }
            int ects = enrollment.getCurricularUnit().getEcts();
            weightedSum += enrollment.getCuGrade() * ects;
            totalEcts += ects;
        }
        if (totalEcts == 0) {
            return null;
        }
        return BigDecimal.valueOf(weightedSum / totalEcts).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    /**
     * Recalculates and stores the grade average of one student.
     */
    @Transactional
    public void recalculate(Student student) {
        student.setGradeAverage(weightedAverage(enrollmentRepository.findByStudent_IdStudent(student.getIdStudent())));
    }

    /**
     * Recalculates the average of every student enrolled in a curricular unit (e.g. after its ECTS change).
     */
    @Transactional
    public void recalculateForUnit(Long idUnit) {
        enrollmentRepository.findByCurricularUnit_IdUnit(idUnit).stream()
                .map(StudentCurricularUnit::getStudent)
                .distinct()
                .forEach(this::recalculate);
    }
}
