package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.StudentProfileResponse;
import com.studymatch.studymatch.dto.StudentProfileResponse.UnitGrade;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentCurricularUnit;
import com.studymatch.studymatch.repository.StudentCurricularUnitRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the profile of a student from their academic record.
 */
@Service
public class StudentProfileService {

    private final StudentRepository studentRepository;
    private final StudentCurricularUnitRepository enrollmentRepository;

    /**
     * Receives the repositories used to read the student and their enrollments.
     */
    public StudentProfileService(StudentRepository studentRepository,
                                 StudentCurricularUnitRepository enrollmentRepository) {
        this.studentRepository = studentRepository;
        this.enrollmentRepository = enrollmentRepository;
    }

    /**
     * Returns the profile of a student.
     * Fails with 404 if the student does not exist, 409 if the student was deactivated (their grades are kept but
     * hidden until they are activated again) and 422 if one of their grades is not between 0 and 20.
     */
    @Transactional(readOnly = true)
    public StudentProfileResponse calculateProfile(Long idStudent) {
        Student student = studentRepository.findById(idStudent)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Estudante " + idStudent + " não encontrado"));
        if (!student.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    student.getNameStudent() + " está desativado(a). Ative-o(a) primeiro.");
        }
        List<StudentCurricularUnit> enrollments = enrollmentRepository.findByStudent_IdStudent(idStudent);
        try {
            return buildProfile(student, enrollments);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage());
        }
    }

    /**
     * Pure calculation of the profile (no database access), so it can be tested on its own.
     * A unit taken in more than one academic year appears once, with its best grade.
     * Throws IllegalArgumentException if a grade is not between 0 and 20
     */
    public static StudentProfileResponse buildProfile(Student student, List<StudentCurricularUnit> enrollments) {
        List<StudentCurricularUnit> graded = new ArrayList<>();
        for (StudentCurricularUnit enrollment : enrollments) {
            Double grade = enrollment.getCuGrade();
            if (grade == null) {
                continue;
            }
            if (grade.isNaN() || !StudentCurricularUnit.isValidGrade(grade)) {
                throw new IllegalArgumentException("Nota inválida (" + grade + ") na UC "
                        + enrollment.getCurricularUnit().getCodeUnit() + ": tem de estar entre 0 e 20");
            }
            graded.add(enrollment);
        }

        return new StudentProfileResponse(
                student.getIdStudent(),
                student.getNumberStudent(),
                student.getGradeAverage(),
                GradeAverageService.bestPerUnit(graded).stream().map(UnitGrade::from).toList());
    }
}
