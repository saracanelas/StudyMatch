package com.studymatch.studymatch.service;

import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.UnitEnrollment;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.GroupAssignmentRepository;
import com.studymatch.studymatch.repository.GroupConfigurationRepository;
import com.studymatch.studymatch.repository.StudentGroupRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.UnitEnrollmentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

/**
 * Associates students (by number, for now) with curricular units, in an academic year (issue #115).
 * The administrator always works in the current academic year; the groups of an assignment use the students of
 * the assignment's year.
 */
@Service
public class EnrollmentService {

    private final UnitEnrollmentRepository enrollmentRepository;
    private final CurricularUnitRepository curricularUnitRepository;
    private final GroupAssignmentRepository assignmentRepository;
    private final GroupConfigurationRepository groupConfigurationRepository;
    private final StudentGroupRepository studentGroupRepository;
    private final NotificationService notificationService;
    private final StudentRepository studentRepository;

    /**
     * Receives the repositories and the notification service used by the enrollments, and the student repository
     * used to refuse students that were deactivated.
     */
    public EnrollmentService(UnitEnrollmentRepository enrollmentRepository,
                             CurricularUnitRepository curricularUnitRepository,
                             GroupAssignmentRepository assignmentRepository,
                             GroupConfigurationRepository groupConfigurationRepository,
                             StudentGroupRepository studentGroupRepository,
                             NotificationService notificationService,
                             StudentRepository studentRepository) {
        this.enrollmentRepository = enrollmentRepository;
        this.curricularUnitRepository = curricularUnitRepository;
        this.assignmentRepository = assignmentRepository;
        this.groupConfigurationRepository = groupConfigurationRepository;
        this.studentGroupRepository = studentGroupRepository;
        this.notificationService = notificationService;
        this.studentRepository = studentRepository;
    }

    /**
     * Returns the student numbers of a curricular unit in the current academic year (active only), or 404 if the
     * unit does not exist.
     */
    @Transactional(readOnly = true)
    public List<String> getStudents(Long idUnit) {
        return getStudents(idUnit, AcademicYears.current());
    }

    /**
     * Returns the student numbers of a curricular unit in the given academic year (active only), or 404 if the unit
     * does not exist. Used to form the groups of an assignment with the students of its year.
     */
    @Transactional(readOnly = true)
    public List<String> getStudents(Long idUnit, String academicYear) {
        return studentNumbers(idUnit, academicYear, true);
    }

    /**
     * Administrator: returns the student numbers removed from a curricular unit in the current academic year, or
     * 404 if the unit does not exist.
     */
    @Transactional(readOnly = true)
    public List<String> getInactiveStudents(Long idUnit) {
        return studentNumbers(idUnit, AcademicYears.current(), false);
    }

    /**
     * Associates a student with a unit in the current academic year. For each open assignment of the unit that is
     * already configured, the student is notified straight away. A student removed from the unit this year is not
     * associated again (409): the administrator reactivates them, so they get back their preferences and groups.
     * A deactivated student is not associated either (409): they must be activated first.
     */
    @Transactional
    public String enrollStudent(Long idUnit, String studentNumber) {
        String number = StudentNumbers.validate(studentNumber);
        CurricularUnit unit = findUnit(idUnit);
        checkStudentActive(number);
        String academicYear = AcademicYears.current();
        Optional<UnitEnrollment> existing = enrollmentRepository
                .findByCurricularUnitIdUnitAndStudentNumberAndAcademicYear(idUnit, number, academicYear);
        if (existing.isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, existing.get().isActive()
                    ? "O aluno " + number + " já está associado à UC " + unit.getCodeUnit()
                    : "O aluno " + number + " foi removido da UC " + unit.getCodeUnit() + ". Para o voltar a associar, reative-o");
        }
        enrollmentRepository.save(new UnitEnrollment(unit, number, academicYear));
        notifyOfOpenAssignments(idUnit, academicYear, number);
        return number;
    }

    /**
     * Removes a student from a unit in the current academic year: the enrollment and their places in the saved
     * groups of that year's assignments (if any) become inactive. The role preferences are kept, but they are
     * ignored while the enrollment is inactive. 404 if the student is not (or no longer) associated with the unit.
     */
    @Transactional
    public void removeStudent(Long idUnit, String studentNumber) {
        String number = StudentNumbers.validate(studentNumber);
        CurricularUnit unit = findUnit(idUnit);
        UnitEnrollment enrollment = enrollmentRepository
                .findByCurricularUnitIdUnitAndStudentNumberAndAcademicYear(idUnit, number, AcademicYears.current())
                .filter(UnitEnrollment::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "O aluno " + number + " não está associado à UC " + unit.getCodeUnit()));
        setActive(enrollment, false);
    }

    /**
     * Administrator can reactivate a student removed from a unit in the current academic year. They get back their
     * role preferences and, if the groups saved then still exist, the same places in the same groups. If the groups
     * were deleted and formed again meanwhile, the student is in no group, like a student enrolled after the groups
     * were saved. 404 if the student was never associated with the unit this year, 409 if they are already active
     * or if the student account was deactivated (it must be activated first).
     */
    @Transactional
    public String reactivateStudent(Long idUnit, String studentNumber) {
        String number = StudentNumbers.validate(studentNumber);
        CurricularUnit unit = findUnit(idUnit);
        checkStudentActive(number);
        UnitEnrollment enrollment = enrollmentRepository
                .findByCurricularUnitIdUnitAndStudentNumberAndAcademicYear(idUnit, number, AcademicYears.current())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "O aluno " + number + " nunca foi associado à UC " + unit.getCodeUnit()));
        if (enrollment.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "O aluno " + number + " já está ativo na UC " + unit.getCodeUnit());
        }
        setActive(enrollment, true);
        return number;
    }

    /**
     * Returns true if the student is actively associated with the unit in the current academic year.
     */
    @Transactional(readOnly = true)
    public boolean isEnrolled(Long idUnit, String studentNumber) {
        return isEnrolled(idUnit, studentNumber, AcademicYears.current());
    }

    /**
     * Returns true if the student is actively associated with the unit in the given academic year.
     */
    @Transactional(readOnly = true)
    public boolean isEnrolled(Long idUnit, String studentNumber, String academicYear) {
        return enrollmentRepository.existsByCurricularUnitIdUnitAndStudentNumberAndAcademicYearAndActiveTrue(
                idUnit, studentNumber, academicYear);
    }

    /**
     * Returns how many active students the unit has in the given academic year.
     */
    @Transactional(readOnly = true)
    public long countStudents(Long idUnit, String academicYear) {
        return enrollmentRepository.countByCurricularUnitIdUnitAndAcademicYearAndActiveTrue(idUnit, academicYear);
    }

    /**
     * The units the student is actively associated with in the given academic year.
     */
    @Transactional(readOnly = true)
    public List<CurricularUnit> getUnitsOf(String studentNumber, String academicYear) {
        return enrollmentRepository.findByStudentNumberAndAcademicYearAndActiveTrue(
                        StudentNumbers.validate(studentNumber), academicYear).stream()
                .map(UnitEnrollment::getCurricularUnit)
                .toList();
    }

    /**
     * Tells a newly enrolled student about each open assignment of the unit in that year that is already
     * configured, in the same words as the students who were there when it was configured.
     */
    private void notifyOfOpenAssignments(Long idUnit, String academicYear, String number) {
        for (GroupAssignment assignment : assignmentRepository
                .findByCurricularUnitIdUnitAndAcademicYearOrderByCreatedAtAscIdAssignmentAsc(idUnit, academicYear)) {
            if (assignment.getStatus() != AssignmentStatus.OPEN) {
                continue;
            }
            groupConfigurationRepository.findByAssignmentIdAssignment(assignment.getIdAssignment())
                    .ifPresent(configuration -> {
                        if (configuration.isColdStart()) {
                            notificationService.notifyColdStartOpened(assignment, List.of(number));
                        } else {
                            notificationService.notifyConfigurationOpened(assignment, List.of(number));
                        }
                    });
        }
    }

    /**
     * The active or inactive student numbers of a unit in an academic year, or 404 if the unit does not exist.
     */
    private List<String> studentNumbers(Long idUnit, String academicYear, boolean active) {
        findUnit(idUnit);
        return enrollmentRepository
                .findByCurricularUnitIdUnitAndAcademicYearAndActiveOrderByStudentNumber(idUnit, academicYear, active)
                .stream()
                .map(UnitEnrollment::getStudentNumber)
                .toList();
    }

    /**
     * Removes a student from every unit they are associated with in the current academic year, as
     * {@link #removeStudent} does for one unit: the enrollments and the places in that year's saved groups become
     * inactive, and the history (previous years, role preferences, quiz answers, grades) is kept.
     * Used when the administrator deactivates the student. Returns the codes of the units the student was removed from.
     */
    @Transactional
    public List<String> removeStudentFromAllUnits(String studentNumber) {
        List<UnitEnrollment> enrollments = enrollmentRepository
                .findByStudentNumberAndAcademicYearAndActiveTrue(studentNumber, AcademicYears.current());
        enrollments.forEach(enrollment -> setActive(enrollment, false));
        return enrollments.stream().map(enrollment -> enrollment.getCurricularUnit().getCodeUnit()).toList();
    }

    /**
     * Fails with 409 if the student with this number exists and was deactivated. Numbers that are not registered
     * students are accepted, as before (the units still identify students only by their number).
     */
    private void checkStudentActive(String number) {
        Student student = studentRepository.findByNumberStudent(number);
        if (student != null && !student.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "O aluno " + number + " está desativado. Ative-o primeiro.");
        }
    }

    /**
     * Activates or deactivates an enrollment together with the student's places in the saved groups of the
     * assignments of that unit and year, if they have any (saved automatically when the transaction ends).
     */
    private void setActive(UnitEnrollment enrollment, boolean active) {
        enrollment.setActive(active);
        studentGroupRepository.findByGroupAssignmentCurricularUnitIdUnitAndGroupAssignmentAcademicYearAndStudentNumber(
                        enrollment.getCurricularUnit().getIdUnit(), enrollment.getAcademicYear(),
                        enrollment.getStudentNumber())
                .forEach(place -> place.setActive(active));
    }

    private CurricularUnit findUnit(Long idUnit) {
        return curricularUnitRepository.findById(idUnit)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "UC " + idUnit + " não encontrada"));
    }
}
