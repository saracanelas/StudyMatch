package com.studymatch.studymatch.service;

import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentCurricularUnit;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.StudentCurricularUnitRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.dto.StudentGradesResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Enrolls students in curricular units and registers their grades,
 * keeping each student's grade average up to date.
 */
@Service
public class StudentCurricularUnitService {

    private final StudentCurricularUnitRepository enrollmentRepository;
    private final StudentRepository studentRepository;
    private final CurricularUnitRepository curricularUnitRepository;
    private final GradeAverageService gradeAverageService;

    /**
     * Receives the repositories and the service that recalculates grade averages.
     */
    public StudentCurricularUnitService(StudentCurricularUnitRepository enrollmentRepository,
                             StudentRepository studentRepository,
                             CurricularUnitRepository curricularUnitRepository,
                             GradeAverageService gradeAverageService) {
        this.enrollmentRepository = enrollmentRepository;
        this.studentRepository = studentRepository;
        this.curricularUnitRepository = curricularUnitRepository;
        this.gradeAverageService = gradeAverageService;
    }

    /**
     * Returns every enrollment of the active students. The enrollments of a deactivated student are kept, but not
     * shown to anyone until they are activated again.
     */
    @Transactional(readOnly = true)
    public List<StudentCurricularUnit> getAllEnrollments() {
        return enrollmentRepository.findByStudent_ActiveTrue();
    }

    /**
     * Returns the enrollments (with grades) of a student, or 404 if the student does not exist.
     * Empty for a deactivated student: their history is kept but hidden until they are activated again.
     */
    @Transactional(readOnly = true)
    public List<StudentCurricularUnit> getEnrollmentsOfStudent(Long idStudent) {
        Student student = findStudentOrThrow(idStudent);
        return student.isActive() ? enrollmentRepository.findByStudent_IdStudent(idStudent) : List.of();
    }

    /**
     * Returns the active students enrolled in a curricular unit, or 404 if the unit does not exist.
     * Deactivated students are left out: their history is kept but hidden until they are activated again.
     */
    @Transactional(readOnly = true)
    public List<StudentCurricularUnit> getEnrollmentsOfUnit(Long idUnit) {
        findUnitOrThrow(idUnit);
        return enrollmentRepository.findByCurricularUnit_IdUnitAndStudent_ActiveTrue(idUnit);
    }

    /**
     * Enrolls a student in a curricular unit without a grade.
     * Fails with 400 if an id is missing, 404 if the student or unit does not exist
     * and 409 if the student is already enrolled in that unit or was deactivated (they must be activated first).
     */
    @Transactional
    public StudentCurricularUnit enroll(Long idStudent, Long idUnit) {
        if (idStudent == null || idUnit == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indique o estudante e a UC");
        }
        Student student = findStudentOrThrow(idStudent);
        checkActive(student);
        CurricularUnit unit = findUnitOrThrow(idUnit);
        if (enrollmentRepository.existsByStudent_IdStudentAndCurricularUnit_IdUnit(idStudent, idUnit)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    student.getNameStudent() + " já está inscrito(a) em " + unit.getNameUnit());
        }
        return enrollmentRepository.save(new StudentCurricularUnit(student, unit));
    }

    /**
     * Returns the units a student is enrolled in, with their grade in each one, and their grade average.
     * The student is identified by the student number; 404 if there is no such student.
     */
    @Transactional(readOnly = true)
    public StudentGradesResponse getGradesOfStudentNumber(String studentNumber) {
        Student student = studentRepository.findByNumberStudent(studentNumber);
        if (student == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Estudante " + studentNumber + " não encontrado");
        }
        List<StudentGradesResponse.UnitGrade> units = enrollmentRepository.findByStudent_IdStudent(student.getIdStudent())
                .stream()
                .map(enrollment -> new StudentGradesResponse.UnitGrade(
                        enrollment.getCurricularUnit().getIdUnit(),
                        enrollment.getCurricularUnit().getCodeUnit(),
                        enrollment.getCurricularUnit().getNameUnit(),
                        enrollment.getCurricularUnit().getEcts(),
                        enrollment.getCuGrade()))
                .sorted(java.util.Comparator.comparing(StudentGradesResponse.UnitGrade::nameUnit,
                        String.CASE_INSENSITIVE_ORDER))
                .toList();
        return new StudentGradesResponse(student.getGradeAverage(), units);
    }

    /**
     * Registers or changes the grade of an enrollment (null clears it) and updates the student's average.
     * Fails with 400 if the grade is not between 0 and 20, 404 if the enrollment does not exist and 409 if the
     * student was deactivated (their history is hidden and cannot be changed until they are activated again).
     */
    @Transactional
    public StudentCurricularUnit setGrade(Long idEnrollment, Double grade) {
        if (grade != null && (grade.isNaN() || !StudentCurricularUnit.isValidGrade(grade))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A nota tem de estar entre 0 e 20");
        }
        StudentCurricularUnit enrollment = findEnrollmentOrThrow(idEnrollment);
        checkActive(enrollment.getStudent());
        enrollment.setCuGrade(grade);
        enrollmentRepository.save(enrollment);
        gradeAverageService.recalculate(enrollment.getStudent());
        return enrollment;
    }

    /**
     * Removes an enrollment and updates the student's average; 404 if it does not exist and 409 if the student was
     * deactivated (their hidden history must not be deleted).
     */
    @Transactional
    public void unenroll(Long idEnrollment) {
        StudentCurricularUnit enrollment = findEnrollmentOrThrow(idEnrollment);
        checkActive(enrollment.getStudent());
        enrollmentRepository.delete(enrollment);
        enrollmentRepository.flush();
        gradeAverageService.recalculate(enrollment.getStudent());
    }

    /**
     * Fails with 409 if the student was deactivated: they cannot be enrolled and their grades cannot be changed
     * until they are activated again.
     */
    private void checkActive(Student student) {
        if (!student.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    student.getNameStudent() + " está desativado(a). Ative-o(a) primeiro.");
        }
    }

    private Student findStudentOrThrow(Long id) {
        return studentRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Estudante " + id + " não encontrado"));
    }

    private CurricularUnit findUnitOrThrow(Long id) {
        return curricularUnitRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "UC " + id + " não encontrada"));
    }

    private StudentCurricularUnit findEnrollmentOrThrow(Long id) {
        return enrollmentRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Inscrição " + id + " não encontrada"));
    }
}
