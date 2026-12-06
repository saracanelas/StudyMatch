package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.GroupConfigurationRequest;
import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.GroupFormationMode;
import com.studymatch.studymatch.repository.GroupConfigurationRepository;
import com.studymatch.studymatch.repository.GroupRepository;
import com.studymatch.studymatch.repository.RolePreferenceRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * The group configuration of a group assignment (issue #115). Configurations are final: once the teacher submits
 * one it cannot be changed. To change it, the teacher of the unit or the administrator deletes it (together with
 * every student answer and the saved groups) and the teacher creates a new one (issue #104). Nothing changes in an
 * archived assignment.
 */
@Service
public class GroupConfigurationService {

    private final GroupConfigurationRepository groupConfigurationRepository;
    private final GroupAssignmentService assignmentService;
    private final RolePreferenceRepository rolePreferenceRepository;
    private final EnrollmentService enrollmentService;
    private final NotificationService notificationService;
    private final GroupRepository groupRepository;

    /**
     * Receives the repositories and services used to read, save and delete group configurations.
     */
    public GroupConfigurationService(GroupConfigurationRepository groupConfigurationRepository,
                                     GroupAssignmentService assignmentService,
                                     RolePreferenceRepository rolePreferenceRepository,
                                     EnrollmentService enrollmentService,
                                     NotificationService notificationService,
                                     GroupRepository groupRepository) {
        this.groupConfigurationRepository = groupConfigurationRepository;
        this.assignmentService = assignmentService;
        this.rolePreferenceRepository = rolePreferenceRepository;
        this.enrollmentService = enrollmentService;
        this.notificationService = notificationService;
        this.groupRepository = groupRepository;
    }

    /**
     * Returns the group configuration of an assignment, or 404 if the assignment or its configuration does not exist.
     */
    @Transactional(readOnly = true)
    public GroupConfiguration getConfiguration(Long idAssignment) {
        GroupAssignment assignment = assignmentService.findAssignment(idAssignment);
        return groupConfigurationRepository.findByAssignmentIdAssignment(idAssignment)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "O trabalho \"" + assignment.getName() + "\" ainda não tem configuração de grupos"));
    }

    /**
     * Creates the (final) group configuration of an assignment and notifies the students of the unit in the
     * assignment's academic year. In cold start mode it has no roles, and the students are told the groups will be
     * formed from the initial quiz instead of being asked to rank roles.
     * Refused if the assignment is archived (409), already has a configuration (409), or if the unit has fewer
     * students that year than one group needs (400).
     */
    @Transactional
    public GroupConfiguration createConfiguration(Long idAssignment, GroupConfigurationRequest request) {
        GroupAssignment assignment = assignmentService.findEditable(idAssignment);
        String code = assignment.getCurricularUnit().getCodeUnit();
        if (groupConfigurationRepository.existsByAssignmentIdAssignment(idAssignment)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "O trabalho \"" + assignment.getName() + "\" já tem configuração de grupos. A configuração é final: "
                            + "para a alterar, elimine-a e crie uma nova");
        }
        Long idUnit = assignment.getCurricularUnit().getIdUnit();
        long studentsInUnit = enrollmentService.countStudents(idUnit, assignment.getAcademicYear());
        if (studentsInUnit < request.numberOfStudents()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A UC " + code + " tem " + studentsInUnit + " aluno(s) associado(s); "
                            + "não é possível formar grupos de " + request.numberOfStudents() + " alunos");
        }
        List<String> students = enrollmentService.getStudents(idUnit, assignment.getAcademicYear());
        if (request.modeOrDefault() == GroupFormationMode.COLD_START) {
            GroupConfiguration configuration = groupConfigurationRepository.save(
                    GroupConfiguration.coldStart(assignment, request.numberOfStudents()));
            notificationService.notifyColdStartOpened(assignment, students);
            return configuration;
        }
        GroupConfiguration configuration = groupConfigurationRepository.save(
                new GroupConfiguration(assignment, request.numberOfStudents(), request.trimmedRoles()));
        notificationService.notifyConfigurationOpened(assignment, students);
        return configuration;
    }

    /**
     * How many students submitted their role preferences for the configuration of the assignment (0 in cold start
     * mode, which has no roles). Shown before the configuration is deleted.
     *
     * @throws ResponseStatusException 404 if the assignment or its configuration does not exist
     */
    @Transactional(readOnly = true)
    public long countPreferences(Long idAssignment) {
        GroupConfiguration configuration = getConfiguration(idAssignment);
        return rolePreferenceRepository.countByGroupConfigurationIdConfiguration(configuration.getIdConfiguration());
    }

    /**
     * Administrator or teacher of the unit: deletes the configuration of an assignment, every role preference
     * submitted for it and the groups saved with it (they were formed with the old roles), so the teacher can create
     * a new one. The assignment is open again and the students of its year are notified.
     *
     * @throws ResponseStatusException 404 if the assignment or its configuration does not exist, 409 if the
     *                                 assignment is archived
     */
    @Transactional
    public void deleteConfiguration(Long idAssignment) {
        GroupAssignment assignment = assignmentService.findEditable(idAssignment);
        GroupConfiguration configuration = getConfiguration(idAssignment);
        rolePreferenceRepository.deleteByGroupConfigurationIdConfiguration(configuration.getIdConfiguration());
        groupRepository.deleteAll(groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(idAssignment));
        groupConfigurationRepository.delete(configuration);
        assignment.setStatus(AssignmentStatus.OPEN);
        notificationService.notifyConfigurationDeleted(assignment,
                enrollmentService.getStudents(assignment.getCurricularUnit().getIdUnit(), assignment.getAcademicYear()));
    }
}
