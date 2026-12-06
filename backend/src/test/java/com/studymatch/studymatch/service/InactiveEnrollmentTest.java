package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.RoleDistributionResponse;
import com.studymatch.studymatch.dto.RoleDistributionResponse.Member;
import com.studymatch.studymatch.dto.SavedGroupsResponse.SavedGroup;
import com.studymatch.studymatch.dto.StudentGroupResponse.Colleague;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Group;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.RolePreference;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.UnitEnrollment;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.GroupAssignmentRepository;
import com.studymatch.studymatch.repository.GroupConfigurationRepository;
import com.studymatch.studymatch.repository.GroupRepository;
import com.studymatch.studymatch.repository.RolePreferenceRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.UnitEnrollmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test when a student removed from a unit if it
 * becomes inactive, disappears from the platform and comes back as they were when reactivated.
 */
@DataJpaTest
@Import({EnrollmentService.class, GroupService.class, RoleDistributionService.class,
        GroupConfigurationService.class, NotificationService.class, ColdStartDistributionService.class,
        GroupAssignmentService.class})
class InactiveEnrollmentTest {

    @Autowired private EnrollmentService enrollmentService;
    @Autowired private GroupService groupService;
    @Autowired private RoleDistributionService distributionService;
    @Autowired private CurricularUnitRepository unitRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private UnitEnrollmentRepository enrollmentRepository;
    @Autowired private GroupAssignmentRepository assignmentRepository;
    @Autowired private GroupConfigurationRepository configurationRepository;
    @Autowired private RolePreferenceRepository preferenceRepository;
    @Autowired private GroupRepository groupRepository;
    @Autowired private TestEntityManager em;

    private static final List<String> ROLES = List.of("Leader", "Developer", "Developer", "Tester");

    private Long idUnit;
    /** "Projeto 1" of SQ in the current academic year: the groups belong to it (issue #115). */
    private Long idAssignment;

    @BeforeEach
    void setUp() {
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, "SQ", "Software Quality"));
        idUnit = unit.getIdUnit();
        GroupAssignment assignment = assignmentRepository.save(
                new GroupAssignment(unit, AcademicYears.current(), "Projeto 1", null));
        idAssignment = assignment.getIdAssignment();
        GroupConfiguration configuration = configurationRepository.save(new GroupConfiguration(assignment, 4, ROLES));
        // Two groups of 4; everyone wants to lead, so Ana (highest average) gets Leader when she takes part
        addStudent(unit, configuration, "1", "Ana", 16.0);
        addStudent(unit, configuration, "2", "Carlos", 14.0);
        addStudent(unit, configuration, "3", "Eva", 13.0);
        addStudent(unit, configuration, "4", "Gonçalo", 11.0);
        addStudent(unit, configuration, "5", "Bruno", 15.0);
        addStudent(unit, configuration, "6", "Diana", 14.0);
        addStudent(unit, configuration, "7", "Filipe", 12.0);
        addStudent(unit, configuration, "8", "Helena", 12.0);
        em.flush();
    }

    private void addStudent(CurricularUnit unit, GroupConfiguration configuration, String number, String name,
                            double average) {
        Student student = new Student(null, number, name, number + "@x.pt", 2024);
        student.setGradeAverage(average);
        studentRepository.save(student);
        enrollmentRepository.save(new UnitEnrollment(unit, number, AcademicYears.current()));
        preferenceRepository.save(new RolePreference(configuration, number, List.of("Leader", "Developer", "Tester")));
    }

    /**
     * Saves group 1 exactly as in the example of the issue (instead of letting the algorithm choose), and
     * group 2 with the other students.
     */
    private void saveExampleGroups() {
        GroupAssignment assignment = assignmentRepository.findById(idAssignment).orElseThrow();
        Group group1 = new Group(assignment, 1, 13.5);
        group1.addMember("1", 16.0, "Leader", 1);
        group1.addMember("2", 14.0, "Developer", 2);
        group1.addMember("3", 13.0, "Developer", 2);
        group1.addMember("4", 11.0, "Tester", 3);
        Group group2 = new Group(assignment, 2, 13.25);
        group2.addMember("5", 15.0, "Leader", 1);
        group2.addMember("6", 14.0, "Developer", 2);
        group2.addMember("7", 12.0, "Developer", 2);
        group2.addMember("8", 12.0, "Tester", 3);
        groupRepository.saveAll(List.of(group1, group2));
        em.flush();
    }

    /** Ends the "request": writes the changes and forgets the loaded entities, so the next read comes from the database. */
    private void nextRequest() {
        em.flush();
        em.clear();
    }

    private SavedGroup group1() {
        return groupService.getGroups(idAssignment).groups().get(0);
    }

    private static List<String> numbersOf(SavedGroup group) {
        return group.members().stream().map(Member::studentNumber).toList();
    }

    @Test
    @DisplayName("removing Ana hides her from group 1 (average 12.67) and reactivating her brings her back (13.5)")
    void removeAndReactivateAfterSaving() {
        saveExampleGroups();
        assertEquals(List.of("1", "2", "3", "4"), numbersOf(group1()));
        assertEquals(13.5, group1().gradeAverage());

        enrollmentService.removeStudent(idUnit, "1");
        nextRequest();

        // The teacher sees Carlos, Eva and Gonçalo, and the average of the three
        assertEquals(List.of("2", "3", "4"), numbersOf(group1()));
        assertEquals(12.67, group1().gradeAverage());
        // The colleagues do not see her, and she gets 403
        assertEquals(List.of(new Colleague("2", "Carlos"), new Colleague("3", "Eva"), new Colleague("4", "Gonçalo")),
                groupService.getStudentGroup(idAssignment, "2").members());
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> groupService.getStudentGroup(idAssignment, "1")).getStatusCode());
        // Only the administrator still sees her, as inactive
        assertFalse(enrollmentService.getStudents(idUnit).contains("1"));
        assertEquals(List.of("1"), enrollmentService.getInactiveStudents(idUnit));
        assertEquals(7, enrollmentService.countStudents(idUnit, AcademicYears.current()));

        enrollmentService.reactivateStudent(idUnit, "1");
        nextRequest();

        // Back to the same group, place and role
        assertEquals(List.of("1", "2", "3", "4"), numbersOf(group1()));
        assertEquals("Leader", group1().members().get(0).role());
        assertEquals(13.5, group1().gradeAverage());
        assertEquals(1, groupService.getStudentGroup(idAssignment, "1").groupNumber());
        assertTrue(enrollmentService.getInactiveStudents(idUnit).isEmpty());
    }

    @Test
    @DisplayName("an inactive student is left out of the distribution, and reactivated before saving comes back with their preference")
    void preferenceKeptWhileInactive() {
        enrollmentService.removeStudent(idUnit, "1");
        nextRequest();

        RoleDistributionResponse withoutAna = distributionService.getDistribution(idAssignment);
        assertEquals(7, withoutAna.numberOfStudents());
        assertTrue(withoutAna.groups().stream().flatMap(g -> g.members().stream())
                .noneMatch(member -> member.studentNumber().equals("1")));
        // The preference was not deleted, only ignored
        assertEquals(8, preferenceRepository.count());

        enrollmentService.reactivateStudent(idUnit, "1");
        nextRequest();

        RoleDistributionResponse withAna = distributionService.getDistribution(idAssignment);
        assertEquals(8, withAna.numberOfStudents());
        assertTrue(withAna.studentsWithoutPreferences().isEmpty());
        Member ana = withAna.groups().stream().flatMap(g -> g.members().stream())
                .filter(member -> member.studentNumber().equals("1")).findFirst().orElseThrow();
        assertEquals("Leader", ana.role());
        assertEquals(1, ana.preferenceRank());
    }

    @Test
    @DisplayName("if the groups were formed again while Ana was inactive, she is reactivated without a group")
    void groupsFormedAgainWhileInactive() {
        saveExampleGroups();
        enrollmentService.removeStudent(idUnit, "1");
        nextRequest();

        groupService.deleteGroups(idAssignment);
        nextRequest();
        groupService.saveGroups(idAssignment);
        nextRequest();
        enrollmentService.reactivateStudent(idUnit, "1");
        nextRequest();

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> groupService.getStudentGroup(idAssignment, "1"));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
        assertTrue(e.getReason().contains("não está em nenhum grupo"));
        assertEquals(7, groupService.getGroups(idAssignment).groups().stream().mapToInt(g -> g.members().size()).sum());
    }
}
