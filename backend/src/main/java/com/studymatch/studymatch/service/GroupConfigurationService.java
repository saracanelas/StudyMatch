package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.GroupConfigurationRequest;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.GroupFormationMode;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.GroupConfigurationRepository;
import com.studymatch.studymatch.repository.GroupRepository;
import com.studymatch.studymatch.repository.RolePreferenceRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Group configurations are final: once the teacher submits one it cannot be changed. To change it, the teacher
 * of the unit or the administrator deletes it (together with every student answer and the saved groups) and the
 * teacher creates a new one (issue #104).
 */
@Service
public class GroupConfigurationService {

    private final GroupConfigurationRepository groupConfigurationRepository;
    private final CurricularUnitRepository curricularUnitRepository;
    private final RolePreferenceRepository rolePreferenceRepository;
    private final EnrollmentService enrollmentService;
    private final NotificationService notificationService;
    private final GroupRepository groupRepository;

    /**
     * Receives the repositories and services used to read, save and delete group configurations.
     */
    public GroupConfigurationService(GroupConfigurationRepository groupConfigurationRepository,
                                     CurricularUnitRepository curricularUnitRepository,
                                     RolePreferenceRepository rolePreferenceRepository,
                                     EnrollmentService enrollmentService,
                                     NotificationService notificationService,
                                     GroupRepository groupRepository) {
        this.groupConfigurationRepository = groupConfigurationRepository;
        this.curricularUnitRepository = curricularUnitRepository;
        this.rolePreferenceRepository = rolePreferenceRepository;
        this.enrollmentService = enrollmentService;
        this.notificationService = notificationService;
        this.groupRepository = groupRepository;
    }

    /**
     * Returns the group configuration of a curricular unit, or 404 if the unit or its configuration does not exist.
     */
    @Transactional(readOnly = true)
    public GroupConfiguration getConfiguration(Long idUnit) {
        findUnit(idUnit);
        return groupConfigurationRepository.findByCurricularUnitIdUnit(idUnit)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "A UC " + idUnit + " ainda não tem configuração de grupos"));
    }

    /**
     * Creates the (final) group configuration of a curricular unit and notifies its students.
     * In cold start mode it has no roles, and the students are told the groups will be formed from the initial quiz
     * instead of being asked to rank roles.
     * Refused if the unit already has one, or if the unit has fewer students than one group needs.
     */
    @Transactional
    public GroupConfiguration createConfiguration(Long idUnit, GroupConfigurationRequest request) {
        CurricularUnit unit = findUnit(idUnit);
        if (groupConfigurationRepository.existsByCurricularUnitIdUnit(idUnit)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A UC " + unit.getCodeUnit() + " já tem configuração de grupos. A configuração é final: "
                            + "para a alterar, elimine-a e crie uma nova");
        }
        long studentsInUnit = enrollmentService.countStudents(idUnit);
        if (studentsInUnit < request.numberOfStudents()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A UC " + unit.getCodeUnit() + " tem " + studentsInUnit + " aluno(s) associado(s); "
                            + "não é possível formar grupos de " + request.numberOfStudents() + " alunos");
        }
        if (request.modeOrDefault() == GroupFormationMode.COLD_START) {
            GroupConfiguration configuration = groupConfigurationRepository.save(
                    GroupConfiguration.coldStart(unit, request.numberOfStudents()));
            notificationService.notifyColdStartOpened(unit, enrollmentService.getStudents(idUnit));
            return configuration;
        }
        GroupConfiguration configuration = groupConfigurationRepository.save(
                new GroupConfiguration(unit, request.numberOfStudents(), request.trimmedRoles()));
        notificationService.notifyConfigurationOpened(unit, enrollmentService.getStudents(idUnit));
        return configuration;
    }

    /**
     * How many students submitted their role preferences for the configuration of the unit (0 in cold start
     * mode, which has no roles). Shown before the configuration is deleted.
     *
     * @throws ResponseStatusException 404 if the unit or its configuration does not exist
     */
    @Transactional(readOnly = true)
    public long countPreferences(Long idUnit) {
        GroupConfiguration configuration = getConfiguration(idUnit);
        return rolePreferenceRepository.countByGroupConfigurationIdConfiguration(configuration.getIdConfiguration());
    }

    /**
     * Administrator or teacher of the unit: deletes the configuration of a unit, every role preference submitted
     * for it and the groups saved with it (they were formed with the old roles), so the teacher can create a new
     * one. The students of the unit are notified.
     */
    @Transactional
    public void deleteConfiguration(Long idUnit) {
        GroupConfiguration configuration = getConfiguration(idUnit);
        rolePreferenceRepository.deleteByGroupConfigurationIdConfiguration(configuration.getIdConfiguration());
        groupRepository.deleteAll(groupRepository.findByCurricularUnitIdUnitOrderByGroupNumber(idUnit));
        groupConfigurationRepository.delete(configuration);
        notificationService.notifyConfigurationDeleted(configuration.getCurricularUnit(),
                enrollmentService.getStudents(idUnit));
    }

    private CurricularUnit findUnit(Long idUnit) {
        return curricularUnitRepository.findById(idUnit)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "UC " + idUnit + " não encontrada"));
    }
}
