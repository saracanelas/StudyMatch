package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.RoleDistributionResponse.GroupSummary;
import com.studymatch.studymatch.dto.RoleDistributionResponse.Member;
import com.studymatch.studymatch.dto.SavedGroupsResponse;
import com.studymatch.studymatch.dto.SavedGroupsResponse.SavedGroup;
import com.studymatch.studymatch.dto.StudentGroupResponse;
import com.studymatch.studymatch.dto.StudentGroupResponse.Colleague;
import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.Group;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentGroup;
import com.studymatch.studymatch.repository.GroupRepository;
import com.studymatch.studymatch.repository.StudentGroupRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Saves the groups formed by the distribution as the final result of a group assignment, and reads them back
 * (issues #55, #115). The groups are formed only with the students of the unit in the assignment's academic year.
 * While nothing is saved, the distribution changes whenever the preferences, grades or enrollments change;
 * once saved, the groups no longer change. To form them again, the teacher of the unit or the administrator
 * deletes them first; the configuration and the preferences stay (issue #104).
 * A student removed from the unit after the groups were saved keeps an inactive place (issue #83): it is hidden
 * from the teacher and the colleagues and left out of the group average, until the student is reactivated.
 */
@Service
public class GroupService {

    private final GroupRepository groupRepository;
    private final StudentGroupRepository studentGroupRepository;
    private final GroupAssignmentService assignmentService;
    private final StudentRepository studentRepository;
    private final RoleDistributionService roleDistributionService;
    private final EnrollmentService enrollmentService;
    private final GroupConfigurationService groupConfigurationService;
    private final ColdStartDistributionService coldStartDistributionService;
    private final NotificationService notificationService;

    /**
     * Receives the repositories and services used to form, save and read the groups.
     */
    public GroupService(GroupRepository groupRepository, StudentGroupRepository studentGroupRepository,
                        GroupAssignmentService assignmentService, StudentRepository studentRepository,
                        RoleDistributionService roleDistributionService, EnrollmentService enrollmentService,
                        GroupConfigurationService groupConfigurationService,
                        ColdStartDistributionService coldStartDistributionService,
                        NotificationService notificationService) {
        this.groupRepository = groupRepository;
        this.studentGroupRepository = studentGroupRepository;
        this.assignmentService = assignmentService;
        this.studentRepository = studentRepository;
        this.roleDistributionService = roleDistributionService;
        this.enrollmentService = enrollmentService;
        this.groupConfigurationService = groupConfigurationService;
        this.coldStartDistributionService = coldStartDistributionService;
        this.notificationService = notificationService;
    }

    /**
     * Teacher: forms the groups with the current data and saves them as the final result. The groups come from
     * the role distribution or, if the configuration is in cold start mode, from the quiz profiles; in that case
     * the role saved for each member is the profile that counted for them. The assignment becomes GROUPS_FORMED.
     *
     * @throws ResponseStatusException 404 if the assignment or its configuration does not exist, 409 if the
     *                                 groups were already saved or the assignment is archived, 400 if the unit has
     *                                 no students in the assignment's year
     */
    @Transactional
    public SavedGroupsResponse saveGroups(Long idAssignment) {
        GroupAssignment assignment = assignmentService.findEditable(idAssignment);
        if (groupRepository.existsByAssignmentIdAssignment(idAssignment)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Os grupos do trabalho \"" + assignment.getName() + "\" já foram guardados. Para os formar de novo, "
                            + "elimine-os primeiro");
        }
        List<GroupSummary> formed = groupConfigurationService.getConfiguration(idAssignment).isColdStart()
                ? coldStartDistributionService.getDistribution(idAssignment).groups()
                : roleDistributionService.getDistribution(idAssignment).groups();
        List<Group> groups = formed.stream().map(summary -> toGroup(assignment, summary)).toList();
        List<Group> saved = groupRepository.saveAll(groups);
        assignment.setStatus(AssignmentStatus.GROUPS_FORMED);
        return toResponse(idAssignment, saved);
    }

    /**
     * Teacher and administrator: the saved groups of an assignment, with the active members, their roles and the
     * average of the active members. If the groups were not saved yet, the list is empty. Archived assignments too.
     *
     * @throws ResponseStatusException 404 if the assignment does not exist
     */
    @Transactional(readOnly = true)
    public SavedGroupsResponse getGroups(Long idAssignment) {
        assignmentService.findAssignment(idAssignment);
        return toResponse(idAssignment, groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(idAssignment));
    }

    /**
     * Administrator or teacher of the unit: deletes the saved groups of an assignment and notifies the students of
     * its year, so the teacher can form them again. The configuration and the preferences are kept, and the
     * assignment is open again.
     *
     * @throws ResponseStatusException 404 if the assignment does not exist or has no saved groups, 409 if it is
     *                                 archived
     */
    @Transactional
    public void deleteGroups(Long idAssignment) {
        GroupAssignment assignment = assignmentService.findEditable(idAssignment);
        List<Group> groups = groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(idAssignment);
        if (groups.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "O trabalho \"" + assignment.getName() + "\" não tem grupos guardados");
        }
        groupRepository.deleteAll(groups); // the members go with them (cascade)
        assignment.setStatus(AssignmentStatus.OPEN);
        notificationService.notifyGroupsDeleted(assignment,
                enrollmentService.getStudents(assignment.getCurricularUnit().getIdUnit(), assignment.getAcademicYear()));
    }

    /**
     * Student: their group in an assignment and who the other members are. Never the roles.
     *
     * @throws ResponseStatusException 400 if the student number is invalid, 404 if the assignment does not exist,
     *                                 its groups were not saved yet or the student is in none of them,
     *                                 403 if the student does not belong to the unit in the assignment's year
     */
    @Transactional(readOnly = true)
    public StudentGroupResponse getStudentGroup(Long idAssignment, String studentNumber) {
        String number = StudentNumbers.validate(studentNumber);
        GroupAssignment assignment = assignmentService.findAssignment(idAssignment);
        String code = assignment.getCurricularUnit().getCodeUnit();
        if (!enrollmentService.isEnrolled(assignment.getCurricularUnit().getIdUnit(), number,
                assignment.getAcademicYear())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "O aluno " + number + " não está associado à UC " + code);
        }
        if (!groupRepository.existsByAssignmentIdAssignment(idAssignment)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Os grupos do trabalho \"" + assignment.getName() + "\" ainda não foram formados");
        }
        Group group = studentGroupRepository.findByGroupAssignmentIdAssignmentAndStudentNumber(idAssignment, number)
                .filter(StudentGroup::isActive)
                .map(StudentGroup::getGroup)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "O aluno " + number + " não está em nenhum grupo do trabalho \"" + assignment.getName() + "\""));
        Map<String, Student> students = studentsOf(List.of(group));
        List<Colleague> members = activeMembers(group).stream()
                .map(member -> new Colleague(member.getStudentNumber(), nameOf(students, member.getStudentNumber())))
                .toList();
        return new StudentGroupResponse(idAssignment, group.getGroupNumber(), members);
    }

    /**
     * Builds the entity of one group of the distribution, with its members in the same order.
     */
    private static Group toGroup(GroupAssignment assignment, GroupSummary summary) {
        Group group = new Group(assignment, summary.groupNumber(), summary.gradeAverage());
        for (Member member : summary.members()) {
            group.addMember(member.studentNumber(), member.gradeAverage(), member.role(), member.preferenceRank());
        }
        return group;
    }

    /**
     * Turns the saved groups into the response of the teacher, with the active members only and the names of
     * the students.
     */
    private SavedGroupsResponse toResponse(Long idAssignment, List<Group> groups) {
        Map<String, Student> students = studentsOf(groups);
        List<SavedGroup> saved = groups.stream()
                .map(group -> {
                    List<StudentGroup> members = activeMembers(group);
                    return new SavedGroup(group.getGroupNumber(), averageOf(members),
                            members.stream()
                                    .map(member -> new Member(member.getStudentNumber(),
                                            nameOf(students, member.getStudentNumber()), member.getGradeAverage(),
                                            member.getRole(), member.getPreferenceRank()))
                                    .toList());
                })
                .toList();
        return new SavedGroupsResponse(idAssignment, groups.isEmpty() ? null : groups.get(0).getCreatedAt(), saved);
    }

    /**
     * The members of a group whose enrollment is active, in the order they were placed.
     */
    private static List<StudentGroup> activeMembers(Group group) {
        return group.getMembers().stream().filter(StudentGroup::isActive).toList();
    }

    /**
     * The mean of the members' averages (saved with the groups), rounded to two decimals like the distribution
     * does. Members without an average are left out; null if none of them has one.
     */
    private static Double averageOf(List<StudentGroup> members) {
        OptionalDouble average = members.stream()
                .map(StudentGroup::getGradeAverage)
                .filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue)
                .average();
        return average.isPresent() ? Math.round(average.getAsDouble() * 100) / 100.0 : null;
    }

    /**
     * The Student records of every active member of the given groups, by number (one query for all of them).
     */
    private Map<String, Student> studentsOf(Collection<Group> groups) {
        List<String> numbers = groups.stream()
                .flatMap(group -> activeMembers(group).stream())
                .map(StudentGroup::getStudentNumber)
                .toList();
        if (numbers.isEmpty()) {
            return Map.of();
        }
        return studentRepository.findByNumberStudentIn(numbers).stream()
                .collect(Collectors.toMap(Student::getNumberStudent, Function.identity()));
    }

    /**
     * The name of a student; null only in the exceptional case of a missing Student record.
     */
    private static String nameOf(Map<String, Student> students, String number) {
        Student student = students.get(number);
        return student == null ? null : student.getNameStudent();
    }
}
