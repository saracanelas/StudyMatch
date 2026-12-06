package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.CurricularUnitResponse;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.GroupFormationMode;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.UnitEnrollment;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.GroupConfigurationRepository;
import com.studymatch.studymatch.repository.StudentGroupRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.UnitEnrollmentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Associates students (by number, for now) with curricular units.
 */
@Service
public class EnrollmentService {

    private final UnitEnrollmentRepository enrollmentRepository;
    private final CurricularUnitRepository curricularUnitRepository;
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
                             GroupConfigurationRepository groupConfigurationRepository,
                             StudentGroupRepository studentGroupRepository,
                             NotificationService notificationService,
                             StudentRepository studentRepository) {
        this.enrollmentRepository = enrollmentRepository;
        this.curricularUnitRepository = curricularUnitRepository;
        this.groupConfigurationRepository = groupConfigurationRepository;
        this.studentGroupRepository = studentGroupRepository;
        this.notificationService = notificationService;
        this.studentRepository = studentRepository;
    }

    /**
     * Returns the student numbers of a curricular unit (active only), or 404 if the unit does not exist.
     */
    @Transactional(readOnly = true)
    public List<String> getStudents(Long idUnit) {
        return studentNumbers(idUnit, true);
    }

    /**
     * Administrator: returns the student numbers removed from a curricular unit, or 404 if the unit does not exist.
     */
    @Transactional(readOnly = true)
    public List<String> getInactiveStudents(Long idUnit) {
        return studentNumbers(idUnit, false);
    }

    /**
     * Associates a student with a unit. If the unit already has an open group configuration,
     * the student is notified straight away. A student removed from the unit is not associated again
     * (409): the administrator reactivates them, so they get back their preference and group.
     * A deactivated student is not associated either (409): they must be activated first.
     */
    @Transactional
    public String enrollStudent(Long idUnit, String studentNumber) {
        String number = StudentNumbers.validate(studentNumber);
        CurricularUnit unit = findUnit(idUnit);
        checkStudentActive(number);
        Optional<UnitEnrollment> existing = enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumber(idUnit, number);
        if (existing.isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, existing.get().isActive()
                    ? "O aluno " + number + " já está associado à UC " + unit.getCodeUnit()
                    : "O aluno " + number + " foi removido da UC " + unit.getCodeUnit() + ". Para o voltar a associar, reative-o");
        }
        enrollmentRepository.save(new UnitEnrollment(unit, number));
        if (groupConfigurationRepository.existsByCurricularUnitIdUnit(idUnit)) {
            notificationService.notifyConfigurationOpened(unit, List.of(number));
        }
        return number;
    }

    /**
     * Removes a student from a unit: the enrollment and their place in the saved groups (if any) become
     * inactive. The role preference is kept, but it is ignored while the enrollment is inactive.
     * 404 if the student is not (or no longer) associated with the unit.
     */
    @Transactional
    public void removeStudent(Long idUnit, String studentNumber) {
        String number = StudentNumbers.validate(studentNumber);
        CurricularUnit unit = findUnit(idUnit);
        UnitEnrollment enrollment = enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumber(idUnit, number)
                .filter(UnitEnrollment::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "O aluno " + number + " não está associado à UC " + unit.getCodeUnit()));
        setActive(enrollment, false);
    }

    /**
     * Administrator can reactivate a student removed from a unit. They get back their role preference and, if the
     * groups saved then still exist, the same place in the same group. If the groups were deleted and formed
     * again meanwhile, the student is in no group, like a student enrolled after the groups were saved.
     * 404 if the student was never associated with the unit, 409 if they are already active in the unit or if the
     * student account was deactivated (it must be activated first).
     */
    @Transactional
    public String reactivateStudent(Long idUnit, String studentNumber) {
        String number = StudentNumbers.validate(studentNumber);
        CurricularUnit unit = findUnit(idUnit);
        checkStudentActive(number);
        UnitEnrollment enrollment = enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumber(idUnit, number)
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
     * Returns true if the student is actively associated with the unit.
     */
    @Transactional(readOnly = true)
    public boolean isEnrolled(Long idUnit, String studentNumber) {
        return enrollmentRepository.existsByCurricularUnitIdUnitAndStudentNumberAndActiveTrue(idUnit, studentNumber);
    }

    /**
     * Returns how many active students the unit has.
     */
    @Transactional(readOnly = true)
    public long countStudents(Long idUnit) {
        return enrollmentRepository.countByCurricularUnitIdUnitAndActiveTrue(idUnit);
    }

    /**
     * Returns only the units of the student whose group configuration is open, in any mode
     * (used to see the student's group).
     */
    @Transactional(readOnly = true)
    public List<CurricularUnitResponse> getOpenUnits(String studentNumber) {
        return getOpenUnits(studentNumber, null);
    }

    /**
     * Returns only the units of the student whose group configuration is open and, if {@code mode} is given, uses
     * that mode. With ROLES these are the units where the student can rank roles: cold start units have no roles.
     */
    @Transactional(readOnly = true)
    public List<CurricularUnitResponse> getOpenUnits(String studentNumber, GroupFormationMode mode) {
        String number = StudentNumbers.validate(studentNumber);
        return enrollmentRepository.findByStudentNumberAndActiveTrue(number).stream()
                .map(UnitEnrollment::getCurricularUnit)
                .filter(unit -> mode == null
                        ? groupConfigurationRepository.existsByCurricularUnitIdUnit(unit.getIdUnit())
                        : groupConfigurationRepository.existsByCurricularUnitIdUnitAndMode(unit.getIdUnit(), mode))
                .sorted(Comparator.comparing(CurricularUnit::getCodeUnit))
                .map(CurricularUnitResponse::from)
                .toList();
    }

    /**
     * The active or inactive student numbers of a unit, or 404 if the unit does not exist.
     */
    private List<String> studentNumbers(Long idUnit, boolean active) {
        findUnit(idUnit);
        return enrollmentRepository.findByCurricularUnitIdUnitAndActiveOrderByStudentNumber(idUnit, active).stream()
                .map(UnitEnrollment::getStudentNumber)
                .toList();
    }

    /**
     * Removes a student from every unit they are associated with, as {@link #removeStudent} does for one unit: the
     * enrollments and the places in saved groups become inactive, and the history (role preferences, quiz answers,
     * grades) is kept. Used when the administrator deactivates the student.
     * Returns the codes of the units the student was removed from.
     */
    @Transactional
    public List<String> removeStudentFromAllUnits(String studentNumber) {
        List<UnitEnrollment> enrollments = enrollmentRepository.findByStudentNumberAndActiveTrue(studentNumber);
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
     * Activates or deactivates an enrollment together with the student's place in the saved groups of the unit,
     * if they have one (saved automatically when the transaction ends).
     */
    private void setActive(UnitEnrollment enrollment, boolean active) {
        enrollment.setActive(active);
        studentGroupRepository.findByGroupCurricularUnitIdUnitAndStudentNumber(
                        enrollment.getCurricularUnit().getIdUnit(), enrollment.getStudentNumber())
                .ifPresent(place -> place.setActive(active));
    }

    private CurricularUnit findUnit(Long idUnit) {
        return curricularUnitRepository.findById(idUnit)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "UC " + idUnit + " não encontrada"));
    }
}
