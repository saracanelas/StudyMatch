package com.studymatch.studymatch.service;

import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.RolePreference;
import com.studymatch.studymatch.repository.RolePreferenceRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Role preferences of the students for a group assignment (issue #115): each student ranks the roles of the
 * assignment's configuration. Only students of the unit in the assignment's academic year can answer, and only
 * while the assignment is open (not after the groups are formed, nor once it is archived).
 */
@Service
public class RolePreferenceService {

    private final RolePreferenceRepository rolePreferenceRepository;
    private final GroupConfigurationService groupConfigurationService;
    private final EnrollmentService enrollmentService;
    private final GroupAssignmentService assignmentService;

    /**
     * Receives the repository of preferences and the services used to find the assignment and its group
     * configuration and to check that the student belongs to the unit.
     */
    public RolePreferenceService(RolePreferenceRepository rolePreferenceRepository,
                                 GroupConfigurationService groupConfigurationService,
                                 EnrollmentService enrollmentService,
                                 GroupAssignmentService assignmentService) {
        this.rolePreferenceRepository = rolePreferenceRepository;
        this.groupConfigurationService = groupConfigurationService;
        this.enrollmentService = enrollmentService;
        this.assignmentService = assignmentService;
    }

    /**
     * Returns the roles a student can rank in an assignment: each role of the configuration once, in the order
     * the teacher wrote them.
     */
    @Transactional(readOnly = true)
    public List<String> getAvailableRoles(Long idAssignment) {
        return availableRoles(rolesConfiguration(idAssignment));
    }

    /**
     * Returns the preference a student already submitted for the assignment, 404 if there is none,
     * or 403 if the student does not belong to the unit in the assignment's year.
     */
    @Transactional(readOnly = true)
    public RolePreference getPreference(Long idAssignment, String studentNumber) {
        checkEnrolled(assignmentService.findAssignment(idAssignment), studentNumber);
        GroupConfiguration configuration = rolesConfiguration(idAssignment);
        return rolePreferenceRepository
                .findByGroupConfigurationIdConfigurationAndStudentNumber(configuration.getIdConfiguration(), studentNumber)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "O aluno " + studentNumber + " ainda não submeteu preferências"));
    }

    /**
     * Saves the ranking of a student, creating it the first time and replacing it afterwards.
     * Every available role must appear exactly once, and only students of the unit can answer. Refused with 409
     * once the groups are formed or the assignment is archived: the preferences would no longer count.
     */
    @Transactional
    public SubmitResult submitPreference(Long idAssignment, String studentNumber, List<String> rankedRoles) {
        GroupAssignment assignment = assignmentService.findAssignment(idAssignment);
        checkEnrolled(assignment, studentNumber);
        GroupConfiguration configuration = rolesConfiguration(idAssignment);
        assignmentService.findEditable(idAssignment);
        if (assignment.getStatus() == AssignmentStatus.GROUPS_FORMED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Os grupos do trabalho \"" + assignment.getName() + "\" já foram formados: "
                            + "as preferências já não podem ser alteradas");
        }
        validateRanking(availableRoles(configuration), rankedRoles);

        return rolePreferenceRepository
                .findByGroupConfigurationIdConfigurationAndStudentNumber(configuration.getIdConfiguration(), studentNumber)
                .map(existing -> {
                    existing.updateRanking(rankedRoles);
                    return new SubmitResult(existing, false); // saved automatically when the transaction ends
                })
                .orElseGet(() -> new SubmitResult(
                        rolePreferenceRepository.save(new RolePreference(configuration, studentNumber, rankedRoles)),
                        true));
    }

    /**
     * The saved preference and whether it was created now (true) or updated (false).
     */
    public record SubmitResult(RolePreference preference, boolean created) {}

    /**
     * The group configuration of the assignment (404 if it has none), refused with 409 in cold start mode:
     * there the groups are formed from the initial quiz, so there are no roles to rank.
     */
    private GroupConfiguration rolesConfiguration(Long idAssignment) {
        GroupConfiguration configuration = groupConfigurationService.getConfiguration(idAssignment);
        if (configuration.isColdStart()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Os grupos deste trabalho são formados a partir do quiz inicial: não há roles para ordenar");
        }
        return configuration;
    }

    private static List<String> availableRoles(GroupConfiguration configuration) {
        return List.copyOf(new LinkedHashSet<>(configuration.getRoles()));
    }

    /**
     * Refuses an invalid student number (400) or a student that is not associated with the unit of the
     * assignment in its academic year (403).
     */
    private void checkEnrolled(GroupAssignment assignment, String studentNumber) {
        StudentNumbers.validate(studentNumber);
        if (!enrollmentService.isEnrolled(assignment.getCurricularUnit().getIdUnit(), studentNumber,
                assignment.getAcademicYear())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "O aluno " + studentNumber + " não está associado a esta UC");
        }
    }

    /**
     * Refuses repeated roles, roles that do not belong to the assignment and missing roles.
     */
    private static void validateRanking(List<String> availableRoles, List<String> rankedRoles) {
        Set<String> seen = new HashSet<>();
        for (String role : rankedRoles) {
            if (!availableRoles.contains(role)) {
                throw badRequest("A role \"" + role + "\" não existe neste trabalho");
            }
            if (!seen.add(role)) {
                throw badRequest("A role \"" + role + "\" está repetida");
            }
        }
        List<String> missing = availableRoles.stream().filter(role -> !seen.contains(role)).toList();
        if (!missing.isEmpty()) {
            throw badRequest("Faltam ordenar as roles: " + String.join(", ", missing));
        }
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
