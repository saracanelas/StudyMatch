package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.RoleDistributionResponse;
import com.studymatch.studymatch.dto.RoleDistributionResponse.GroupSummary;
import com.studymatch.studymatch.dto.RoleDistributionResponse.Member;
import com.studymatch.studymatch.dto.RoleDistributionResponse.RoleSummary;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.RolePreference;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.repository.RolePreferenceRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.service.RoleDistributionAlgorithm.Assignment;
import com.studymatch.studymatch.service.RoleDistributionAlgorithm.Candidate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Connects the database to {@link RoleDistributionAlgorithm}: loads the students, preferences and grade
 * averages of a group assignment (the students of its unit in its academic year, issue #115), runs the algorithm and turns the result into the response of the endpoint.
 * Nothing is saved: the distribution is calculated on every request. Since the algorithm is deterministic,
 * it only changes when the students, their preferences or their grades change.
 */
@Service
public class RoleDistributionService {

    private final GroupConfigurationService groupConfigurationService;
    private final EnrollmentService enrollmentService;
    private final RolePreferenceRepository rolePreferenceRepository;
    private final StudentRepository studentRepository;

    /**
     * Receives the services and repositories used to read the data of the unit.
     */
    public RoleDistributionService(GroupConfigurationService groupConfigurationService,
                                   EnrollmentService enrollmentService,
                                   RolePreferenceRepository rolePreferenceRepository,
                                   StudentRepository studentRepository) {
        this.groupConfigurationService = groupConfigurationService;
        this.enrollmentService = enrollmentService;
        this.rolePreferenceRepository = rolePreferenceRepository;
        this.studentRepository = studentRepository;
    }

    /**
     * Calculates the distribution of the students of an assignment by role and by group, with the current data.
     *
     * @param idAssignment the id of the group assignment
     * @return the roles, the groups and the students who did not submit preferences
     * @throws ResponseStatusException 404 if the assignment or its group configuration does not exist,
     *                                 409 if the configuration is in cold start mode (it has no roles),
     *                                 400 if the unit has no students
     */
    @Transactional(readOnly = true)
    public RoleDistributionResponse getDistribution(Long idAssignment) {
        GroupConfiguration configuration = groupConfigurationService.getConfiguration(idAssignment);
        // Every configuration belongs to an assignment (mandatory column), and every assignment to a unit
        GroupAssignment assignment = configuration.getAssignment();
        CurricularUnit unit = assignment.getCurricularUnit();
        if (configuration.isColdStart()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "O trabalho \"" + assignment.getName() + "\" forma os grupos em modo cold start, sem roles");
        }
        List<String> studentNumbers = enrollmentService.getStudents(unit.getIdUnit(), assignment.getAcademicYear());
        if (studentNumbers.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A UC " + unit.getCodeUnit() + " não tem alunos associados para distribuir");
        }

        // Preferences by student number; only students still enrolled in the unit count
        Map<String, RolePreference> preferences = rolePreferenceRepository
                .findByGroupConfigurationIdConfiguration(configuration.getIdConfiguration()).stream()
                .filter(preference -> studentNumbers.contains(preference.getStudentNumber()))
                .collect(Collectors.toMap(RolePreference::getStudentNumber, Function.identity()));
        // Students by number, for the name and the grade average (one query for all of them)
        Map<String, Student> students = studentRepository.findByNumberStudentIn(studentNumbers).stream()
                .collect(Collectors.toMap(Student::getNumberStudent, Function.identity()));

        // Run the algorithm with only the data it needs
        List<Candidate> candidates = studentNumbers.stream()
                .map(number -> toCandidate(number, students.get(number), preferences.get(number)))
                .toList();

        RoleDistributionAlgorithm.Result result =
                RoleDistributionAlgorithm.distribute(configuration.getRoles(), candidates);

        // Turn the result into the response; a role's capacity is (times it appears in a group) x (groups)
        List<RoleSummary> roles = result.studentsByRole().entrySet().stream()
                .map(entry -> new RoleSummary(entry.getKey(),
                        Collections.frequency(configuration.getRoles(), entry.getKey()) * result.numberOfGroups(),
                        entry.getValue().stream().map(a -> toMember(a, students)).toList()))
                .toList();
        List<GroupSummary> groups = IntStream.range(0, result.groups().size())
                .mapToObj(i -> toGroup(i + 1, result.groups().get(i), students))
                .toList();
        List<String> withoutPreferences = studentNumbers.stream()
                .filter(number -> !preferences.containsKey(number))
                .toList();

        return new RoleDistributionResponse(idAssignment, studentNumbers.size(), configuration.getNumberOfStudents(),
                result.numberOfGroups(), withoutPreferences, roles, groups);
    }

    /**
     * Builds the input of the algorithm for one student; the preference may be missing.
     * Safeguard only: every enrolled student is expected to have a Student record with an average. If, in an
     * exceptional case, the record is missing, the student is still distributed, without an average.
     */
    private static Candidate toCandidate(String number, Student student, RolePreference preference) {
        return new Candidate(number,
                student == null ? null : student.getGradeAverage(),
                preference == null ? List.of() : List.copyOf(preference.getRankedRoles()));
    }

    /**
     * Turns a student placed by the algorithm into a member of the response, adding their name
     * (null only in the exceptional case of a missing Student record).
     */
    private static Member toMember(Assignment assignment, Map<String, Student> students) {
        Student student = students.get(assignment.candidate().studentNumber());
        return new Member(assignment.candidate().studentNumber(),
                student == null ? null : student.getNameStudent(),
                assignment.candidate().gradeAverage(),
                assignment.role(),
                assignment.preferenceRank());
    }

    /**
     * Builds one group of the response. Its average is the mean of the members' averages, rounded to two
     * decimals. Safeguard only: members without an average (not expected) are left out of it, and it is null
     * if none of them has one.
     */
    private static GroupSummary toGroup(int number, List<Assignment> members, Map<String, Student> students) {
        List<Double> averages = members.stream()
                .map(a -> a.candidate().gradeAverage())
                .filter(Objects::nonNull)
                .toList();
        Double average = averages.isEmpty() ? null
                : Math.round(averages.stream().mapToDouble(Double::doubleValue).average().orElseThrow() * 100) / 100.0;
        return new GroupSummary(number, average, members.stream().map(a -> toMember(a, students)).toList());
    }
}
