package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.RoleDistributionResponse.GroupSummary;
import com.studymatch.studymatch.dto.RoleDistributionResponse.Member;
import com.studymatch.studymatch.dto.SavedGroupsResponse;
import com.studymatch.studymatch.dto.SavedGroupsResponse.SavedGroup;
import com.studymatch.studymatch.dto.StudentGroupResponse;
import com.studymatch.studymatch.dto.StudentGroupResponse.Colleague;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Group;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentGroup;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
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
 * Saves the groups formed by the distribution as the final result of a unit, and reads them back (issue #55).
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
    private final CurricularUnitRepository curricularUnitRepository;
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
                        CurricularUnitRepository curricularUnitRepository, StudentRepository studentRepository,
                        RoleDistributionService roleDistributionService, EnrollmentService enrollmentService,
                        GroupConfigurationService groupConfigurationService,
                        ColdStartDistributionService coldStartDistributionService,
                        NotificationService notificationService) {
        this.groupRepository = groupRepository;
        this.studentGroupRepository = studentGroupRepository;
        this.curricularUnitRepository = curricularUnitRepository;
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
     * the role saved for each member is the profile that counted for them.
     *
     * @throws ResponseStatusException 404 if the unit or its configuration does not exist, 409 if the groups
     *                                 were already saved, 400 if the unit has no students
     */
    @Transactional
    public SavedGroupsResponse saveGroups(Long idUnit) {
        CurricularUnit unit = findUnit(idUnit);
        if (groupRepository.existsByCurricularUnitIdUnit(idUnit)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Os grupos da UC " + unit.getCodeUnit() + " já foram guardados. Para os formar de novo, "
                            + "elimine-os primeiro");
        }
        List<GroupSummary> formed = groupConfigurationService.getConfiguration(idUnit).isColdStart()
                ? coldStartDistributionService.getDistribution(idUnit).groups()
                : roleDistributionService.getDistribution(idUnit).groups();
        List<Group> groups = formed.stream().map(summary -> toGroup(unit, summary)).toList();
        return toResponse(idUnit, groupRepository.saveAll(groups));
    }

    /**
     * Teacher and administrator: the saved groups of a unit, with the active members, their roles and the
     * average of the active members. If the groups were not saved yet, the list is empty.
     *
     * @throws ResponseStatusException 404 if the unit does not exist
     */
    @Transactional(readOnly = true)
    public SavedGroupsResponse getGroups(Long idUnit) {
        findUnit(idUnit);
        return toResponse(idUnit, groupRepository.findByCurricularUnitIdUnitOrderByGroupNumber(idUnit));
    }

    /**
     * Administrator or teacher of the unit: deletes the saved groups of a unit and notifies its students, so the
     * teacher can form them again. The configuration and the preferences are kept.
     *
     * @throws ResponseStatusException 404 if the unit does not exist or has no saved groups
     */
    @Transactional
    public void deleteGroups(Long idUnit) {
        CurricularUnit unit = findUnit(idUnit);
        List<Group> groups = groupRepository.findByCurricularUnitIdUnitOrderByGroupNumber(idUnit);
        if (groups.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "A UC " + unit.getCodeUnit() + " não tem grupos guardados");
        }
        groupRepository.deleteAll(groups); // the members go with them (cascade)
        notificationService.notifyGroupsDeleted(unit, enrollmentService.getStudents(idUnit));
    }

    /**
     * Student: their group in a unit and who the other members are. Never the roles.
     *
     * @throws ResponseStatusException 400 if the student number is invalid, 404 if the unit does not exist,
     *                                 its groups were not saved yet or the student is in none of them,
     *                                 403 if the student does not belong to the unit
     */
    @Transactional(readOnly = true)
    public StudentGroupResponse getStudentGroup(Long idUnit, String studentNumber) {
        String number = StudentNumbers.validate(studentNumber);
        CurricularUnit unit = findUnit(idUnit);
        if (!enrollmentService.isEnrolled(idUnit, number)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "O aluno " + number + " não está associado à UC " + unit.getCodeUnit());
        }
        if (!groupRepository.existsByCurricularUnitIdUnit(idUnit)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Os grupos da UC " + unit.getCodeUnit() + " ainda não foram formados");
        }
        Group group = studentGroupRepository.findByGroupCurricularUnitIdUnitAndStudentNumber(idUnit, number)
                .filter(StudentGroup::isActive)
                .map(StudentGroup::getGroup)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "O aluno " + number + " não está em nenhum grupo da UC " + unit.getCodeUnit()));

        Map<String, Student> students = studentsOf(List.of(group));
        List<Colleague> members = activeMembers(group).stream()
                .map(member -> new Colleague(member.getStudentNumber(), nameOf(students, member.getStudentNumber())))
                .toList();
        return new StudentGroupResponse(idUnit, group.getGroupNumber(), members);
    }

    /**
     * Builds the entity of one group of the distribution, with its members in the same order.
     */
    private static Group toGroup(CurricularUnit unit, GroupSummary summary) {
        Group group = new Group(unit, summary.groupNumber(), summary.gradeAverage());
        for (Member member : summary.members()) {
            group.addMember(member.studentNumber(), member.gradeAverage(), member.role(), member.preferenceRank());
        }
        return group;
    }

    /**
     * Turns the saved groups into the response of the teacher, with the active members only and the names of
     * the students.
     */
    private SavedGroupsResponse toResponse(Long idUnit, List<Group> groups) {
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
        return new SavedGroupsResponse(idUnit, groups.isEmpty() ? null : groups.get(0).getCreatedAt(), saved);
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

    private CurricularUnit findUnit(Long idUnit) {
        return curricularUnitRepository.findById(idUnit)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "UC " + idUnit + " não encontrada"));
    }
}
