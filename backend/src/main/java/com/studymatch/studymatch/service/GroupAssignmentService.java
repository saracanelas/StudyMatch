package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.GroupAssignmentRequest;
import com.studymatch.studymatch.dto.GroupAssignmentResponse;
import com.studymatch.studymatch.dto.GroupAssignmentUpdateRequest;
import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.GroupFormationMode;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.GroupAssignmentRepository;
import com.studymatch.studymatch.repository.GroupConfigurationRepository;
import com.studymatch.studymatch.repository.GroupRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Group assignments ("trabalhos") of the curricular units, one academic year each (issue #115). Only the teacher of
 * the unit creates, renames and archives them; the configuration, the preferences and the groups belong to them.
 * An archived assignment, or one of a past academic year, is read only.
 */
@Service
public class GroupAssignmentService {

    private final GroupAssignmentRepository assignmentRepository;
    private final CurricularUnitRepository curricularUnitRepository;
    private final TeacherRepository teacherRepository;
    private final GroupConfigurationRepository groupConfigurationRepository;
    private final GroupRepository groupRepository;
    private final EnrollmentService enrollmentService;

    /**
     * Receives the repositories used to read and save the assignments and to describe them (configuration and
     * groups), and the enrollments used to find the assignments of a student.
     */
    public GroupAssignmentService(GroupAssignmentRepository assignmentRepository,
                                  CurricularUnitRepository curricularUnitRepository,
                                  TeacherRepository teacherRepository,
                                  GroupConfigurationRepository groupConfigurationRepository,
                                  GroupRepository groupRepository,
                                  EnrollmentService enrollmentService) {
        this.assignmentRepository = assignmentRepository;
        this.curricularUnitRepository = curricularUnitRepository;
        this.teacherRepository = teacherRepository;
        this.groupConfigurationRepository = groupConfigurationRepository;
        this.groupRepository = groupRepository;
        this.enrollmentService = enrollmentService;
    }

    /**
     * The assignments of a unit, newest academic year first. Without {@code includeArchived} only the ones that are
     * not archived (which are always of the current year).
     *
     * @throws ResponseStatusException 404 if the unit does not exist
     */
    @Transactional(readOnly = true)
    public List<GroupAssignmentResponse> getAssignments(Long idUnit, boolean includeArchived) {
        findUnit(idUnit);
        String currentYear = AcademicYears.current();
        return assignmentRepository.findByCurricularUnitIdUnitOrderByAcademicYearDescCreatedAtAscIdAssignmentAsc(idUnit)
                .stream()
                .filter(assignment -> includeArchived || !assignment.isArchivedIn(currentYear))
                .map(this::toResponse)
                .toList();
    }

    /**
     * One assignment.
     *
     * @throws ResponseStatusException 404 if it does not exist
     */
    @Transactional(readOnly = true)
    public GroupAssignmentResponse getAssignment(Long idAssignment) {
        return toResponse(findAssignment(idAssignment));
    }

    /**
     * Teacher of the unit: creates an open assignment in the current academic year.
     *
     * @param idTeacher the logged-in teacher, saved as the one who created it
     * @throws ResponseStatusException 404 if the unit does not exist, 409 if the unit already has an assignment with
     *                                 that name this year
     */
    @Transactional
    public GroupAssignmentResponse createAssignment(Long idUnit, GroupAssignmentRequest request, Long idTeacher) {
        CurricularUnit unit = findUnit(idUnit);
        String academicYear = AcademicYears.current();
        String name = request.name().trim();
        checkNameIsFree(unit, academicYear, name);
        Teacher teacher = idTeacher == null ? null : teacherRepository.findById(idTeacher).orElse(null);
        return toResponse(assignmentRepository.save(new GroupAssignment(unit, academicYear, name, teacher)));
    }

    /**
     * Teacher of the unit: renames and/or archives an assignment. Archiving is final.
     *
     * @throws ResponseStatusException 400 if nothing is sent or the status is not ARCHIVED, 404 if the assignment
     *                                 does not exist, 409 if it is already archived or the new name is taken
     */
    @Transactional
    public GroupAssignmentResponse updateAssignment(Long idAssignment, GroupAssignmentUpdateRequest request) {
        if (request.name() == null && request.status() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indique o novo nome ou arquive o trabalho");
        }
        if (request.status() != null && request.status() != AssignmentStatus.ARCHIVED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "O estado de um trabalho só pode ser mudado para arquivado");
        }
        GroupAssignment assignment = findEditable(idAssignment);
        if (request.name() != null) {
            String name = request.name().trim();
            if (!name.equalsIgnoreCase(assignment.getName())) {
                checkNameIsFree(assignment.getCurricularUnit(), assignment.getAcademicYear(), name);
            }
            assignment.setName(name);
        }
        if (request.status() == AssignmentStatus.ARCHIVED) {
            assignment.setStatus(AssignmentStatus.ARCHIVED);
        }
        return toResponse(assignment); // saved automatically when the transaction ends
    }

    /**
     * Student: the assignments they can work on now, that is, the configured assignments of the current academic
     * year that are not archived, in the units where the student is enrolled this year. With {@code mode}, only the
     * assignments configured in that mode (with ROLES, the ones where the student ranks roles).
     *
     * @throws ResponseStatusException 400 if the student number is invalid
     */
    @Transactional(readOnly = true)
    public List<GroupAssignmentResponse> getStudentAssignments(String studentNumber, GroupFormationMode mode) {
        String currentYear = AcademicYears.current();
        return enrollmentService.getUnitsOf(studentNumber, currentYear).stream()
                .sorted(Comparator.comparing(CurricularUnit::getCodeUnit))
                .flatMap(unit -> assignmentRepository
                        .findByCurricularUnitIdUnitAndAcademicYearOrderByCreatedAtAscIdAssignmentAsc(unit.getIdUnit(),
                                currentYear)
                        .stream())
                .filter(assignment -> !assignment.isArchivedIn(currentYear))
                .map(this::toResponse)
                .filter(response -> response.mode() != null && (mode == null || response.mode() == mode))
                .toList();
    }

    /**
     * The assignment with the given id.
     *
     * @throws ResponseStatusException 404 if it does not exist
     */
    @Transactional(readOnly = true)
    public GroupAssignment findAssignment(Long idAssignment) {
        return assignmentRepository.findById(idAssignment)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Trabalho " + idAssignment + " não encontrado"));
    }

    /**
     * The assignment with the given id, if it can still be changed.
     *
     * @throws ResponseStatusException 404 if it does not exist, 409 if it is archived (or of a past academic year)
     */
    @Transactional(readOnly = true)
    public GroupAssignment findEditable(Long idAssignment) {
        GroupAssignment assignment = findAssignment(idAssignment);
        if (assignment.isArchivedIn(AcademicYears.current())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "O trabalho \"" + assignment.getName() + "\" (" + assignment.getAcademicYear()
                            + ") está arquivado e só pode ser consultado");
        }
        return assignment;
    }

    private void checkNameIsFree(CurricularUnit unit, String academicYear, String name) {
        if (assignmentRepository.existsByCurricularUnitIdUnitAndAcademicYearAndNameIgnoreCase(unit.getIdUnit(),
                academicYear, name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A UC " + unit.getCodeUnit() + " já tem um trabalho \"" + name + "\" em " + academicYear);
        }
    }

    private GroupAssignmentResponse toResponse(GroupAssignment assignment) {
        CurricularUnit unit = assignment.getCurricularUnit();
        Optional<GroupConfiguration> configuration =
                groupConfigurationRepository.findByAssignmentIdAssignment(assignment.getIdAssignment());
        Teacher teacher = assignment.getCreatedBy();
        return new GroupAssignmentResponse(assignment.getIdAssignment(), unit.getIdUnit(), unit.getCodeUnit(),
                unit.getNameUnit(), assignment.getAcademicYear(), assignment.getName(),
                assignment.statusIn(AcademicYears.current()), assignment.getCreatedAt(),
                teacher == null ? null : teacher.getNameTeacher(),
                configuration.map(GroupConfiguration::getMode).orElse(null),
                configuration.map(GroupConfiguration::getNumberOfStudents).orElse(null),
                groupRepository.countByAssignmentIdAssignment(assignment.getIdAssignment()));
    }

    private CurricularUnit findUnit(Long idUnit) {
        return curricularUnitRepository.findById(idUnit)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "UC " + idUnit + " não encontrada"));
    }
}
