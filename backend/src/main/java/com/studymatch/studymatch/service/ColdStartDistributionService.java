package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.ColdStartDistributionResponse;
import com.studymatch.studymatch.dto.RoleDistributionResponse.GroupSummary;
import com.studymatch.studymatch.dto.RoleDistributionResponse.Member;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.QuizResult;
import com.studymatch.studymatch.model.QuizRole;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.repository.QuizResultRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.service.ColdStartAlgorithm.Candidate;
import com.studymatch.studymatch.service.ColdStartAlgorithm.Placement;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Connects the database to {@link ColdStartAlgorithm}: loads the students of a group assignment (the students of
 * its unit in its academic year, issue #115) and the profiles
 * of their quiz, runs the algorithm and turns the result into the response of the endpoint.
 * Nothing is saved: the groups are calculated on every request and only change when the students or
 * their quiz answers change. {@link GroupService} saves them.
 */
@Service
public class ColdStartDistributionService {

    private final GroupConfigurationService groupConfigurationService;
    private final EnrollmentService enrollmentService;
    private final QuizResultRepository quizResultRepository;
    private final StudentRepository studentRepository;

    /**
     * Receives the services and repositories used to read the data of the unit.
     */
    public ColdStartDistributionService(GroupConfigurationService groupConfigurationService,
                                        EnrollmentService enrollmentService,
                                        QuizResultRepository quizResultRepository,
                                        StudentRepository studentRepository) {
        this.groupConfigurationService = groupConfigurationService;
        this.enrollmentService = enrollmentService;
        this.quizResultRepository = quizResultRepository;
        this.studentRepository = studentRepository;
    }

    /**
     * Forms the groups of an assignment in cold start mode with the current data. The quiz profile belongs to the
     * student, not to the assignment, so every assignment uses the profile the student already has.
     *
     * @param idAssignment the id of the group assignment
     * @return the groups and the students who did not answer the quiz
     * @throws ResponseStatusException 404 if the assignment or its group configuration does not exist,
     *                                 409 if the configuration uses roles, 400 if the unit has no students
     */
    @Transactional(readOnly = true)
    public ColdStartDistributionResponse getDistribution(Long idAssignment) {
        GroupConfiguration configuration = groupConfigurationService.getConfiguration(idAssignment);
        // Every configuration belongs to an assignment (mandatory column), and every assignment to a unit
        GroupAssignment assignment = configuration.getAssignment();
        CurricularUnit unit = assignment.getCurricularUnit();
        if (!configuration.isColdStart()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "O trabalho \"" + assignment.getName() + "\" forma os grupos por roles, não em modo cold start");
        }
        List<String> studentNumbers = enrollmentService.getStudents(unit.getIdUnit(), assignment.getAcademicYear());
        if (studentNumbers.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A UC " + unit.getCodeUnit() + " não tem alunos associados para distribuir");
        }

        // Dominant profiles by student number; only the students who answered the quiz are here
        Map<String, Set<QuizRole>> profiles = quizResultRepository.findByStudent_NumberStudentIn(studentNumbers).stream()
                .collect(Collectors.toMap(result -> result.getStudent().getNumberStudent(),
                        ColdStartDistributionService::profilesOf));
        // Students by number, for the name and the grade average (one query for all of them)
        Map<String, Student> students = studentRepository.findByNumberStudentIn(studentNumbers).stream()
                .collect(Collectors.toMap(Student::getNumberStudent, Function.identity()));

        List<Candidate> candidates = studentNumbers.stream()
                .map(number -> new Candidate(number, profiles.getOrDefault(number, Set.of())))
                .toList();
        List<List<Placement>> formed = ColdStartAlgorithm.formGroups(configuration.getNumberOfStudents(), candidates);

        List<GroupSummary> groups = IntStream.range(0, formed.size())
                .mapToObj(i -> toGroup(i + 1, formed.get(i), students))
                .toList();
        List<String> withoutQuiz = studentNumbers.stream().filter(number -> !profiles.containsKey(number)).toList();
        return new ColdStartDistributionResponse(idAssignment, studentNumbers.size(), configuration.getNumberOfStudents(),
                groups.size(), withoutQuiz, groups);
    }

    /**
     * The dominant profiles of a quiz result: the profile with most answers, or every profile tied with it.
     */
    static Set<QuizRole> profilesOf(QuizResult result) {
        List<QuizRole> dominant = QuizService.dominantRoles(QuizService.scoresOf(result.getAnswers()));
        return dominant.isEmpty() ? Set.of() : EnumSet.copyOf(dominant);
    }

    /**
     * Builds one group of the response. The role of each member is the profile that counted for them (null
     * without quiz). Its average is the mean of the members' averages, rounded to two decimals, leaving out the
     * members without one (in cold start nobody may have grades yet, so it is often null).
     */
    private static GroupSummary toGroup(int number, List<Placement> placements, Map<String, Student> students) {
        List<Member> members = placements.stream().map(placement -> {
            String studentNumber = placement.candidate().studentNumber();
            Student student = students.get(studentNumber);
            return new Member(studentNumber,
                    student == null ? null : student.getNameStudent(),
                    student == null ? null : student.getGradeAverage(),
                    placement.profile() == null ? null : placement.profile().name(),
                    null);
        }).toList();
        List<Double> averages = members.stream().map(Member::gradeAverage).filter(Objects::nonNull).toList();
        Double average = averages.isEmpty() ? null
                : Math.round(averages.stream().mapToDouble(Double::doubleValue).average().orElseThrow() * 100) / 100.0;
        return new GroupSummary(number, average, members);
    }
}
