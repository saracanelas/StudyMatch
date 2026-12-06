package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.RoleDistributionResponse;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.RolePreference;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.repository.RolePreferenceRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests of {@link RoleDistributionService}. The services and repositories it uses are replaced by
 * Mockito mocks, so no database is needed: each test says what the mocks return and checks the response
 * the service builds. The algorithm itself is not mocked (it is tested in {@link RoleDistributionAlgorithmTest}).
 */
class RoleDistributionServiceTest {

    private GroupConfigurationService configurationService;
    private EnrollmentService enrollmentService;
    private RolePreferenceRepository preferenceRepository;
    private StudentRepository studentRepository;
    private RoleDistributionService service;

    // Assignment 1: "Projeto 1" of SQ in 2026/27; its groups use the SQ students of that year
    private final GroupAssignment assignment =
            new GroupAssignment(new CurricularUnit(1L, "SQ", "Software Quality"), "2026/27", "Projeto 1", null);
    // Groups of 2: one Leader and one Tester per group
    private final GroupConfiguration configuration = new GroupConfiguration(assignment, 2, List.of("Leader", "Tester"));

    /**
     * Runs before each test: creates fresh mocks and the service under test, and makes unit 1 return the
     * configuration above.
     */
    @BeforeEach
    void setUp() {
        configurationService = Mockito.mock(GroupConfigurationService.class);
        enrollmentService = Mockito.mock(EnrollmentService.class);
        preferenceRepository = Mockito.mock(RolePreferenceRepository.class);
        studentRepository = Mockito.mock(StudentRepository.class);
        service = new RoleDistributionService(configurationService, enrollmentService,
                preferenceRepository, studentRepository);
        when(configurationService.getConfiguration(1L)).thenReturn(configuration);
    }

    /**
     * A student record with the given number, name and grade average (null = no average).
     */
    private static Student student(String number, String name, Double average) {
        Student student = new Student(null, number, name, number + "@x.pt", 2024);
        student.setGradeAverage(average);
        return student;
    }

    @Test
    @DisplayName("getDistribution returns the roles, the groups and who did not submit preferences")
    void distribution() {
        // 4 students enrolled; "4" did not answer; "99" answered but is no longer enrolled, so must be ignored
        when(enrollmentService.getStudents(1L, "2026/27")).thenReturn(List.of("1", "2", "3", "4"));
        when(preferenceRepository.findByGroupConfigurationIdConfiguration(any())).thenReturn(List.of(
                new RolePreference(configuration, "1", List.of("Leader", "Tester")),
                new RolePreference(configuration, "2", List.of("Tester", "Leader")),
                new RolePreference(configuration, "3", List.of("Leader", "Tester")),
                new RolePreference(configuration, "99", List.of("Leader", "Tester")))); // no longer enrolled
        when(studentRepository.findByNumberStudentIn(any())).thenReturn(List.of(
                student("1", "Ana", 18.0), student("2", "Bruno", 12.0),
                student("3", "Carla", 14.0), student("4", "Duarte", 11.0)));

        RoleDistributionResponse response = service.getDistribution(1L);

        // General data: 4 students in groups of 2 gives 2 groups
        assertEquals(1L, response.idAssignment());
        assertEquals(4, response.numberOfStudents());
        assertEquals(2, response.groupSize());
        assertEquals(2, response.numberOfGroups());
        assertEquals(List.of("4"), response.studentsWithoutPreferences());

        // Roles: in the teacher's order. Leader has 2 places (1 per group x 2 groups), taken by Ana and Carla
        assertEquals(List.of("Leader", "Tester"), response.roles().stream().map(RoleDistributionResponse.RoleSummary::role).toList());
        RoleDistributionResponse.RoleSummary leaders = response.roles().get(0);
        assertEquals(2, leaders.capacity());
        assertEquals(List.of("1", "3"), leaders.students().stream().map(RoleDistributionResponse.Member::studentNumber).toList());
        assertEquals("Ana", leaders.students().get(0).nameStudent()); // the name comes from the Student record
        assertEquals(1, leaders.students().get(0).preferenceRank());

        // Groups. Testers: Bruno (12.0) then Duarte (11.0, no preferences). Leader 1 -> 2, Tester 2 -> 1
        RoleDistributionResponse.GroupSummary first = response.groups().get(0);
        assertEquals(1, first.groupNumber());
        assertEquals(List.of("1", "4"), first.members().stream().map(RoleDistributionResponse.Member::studentNumber).toList());
        assertEquals(14.5, first.gradeAverage()); // (18 + 11) / 2
        assertNull(first.members().get(1).preferenceRank()); // Duarte did not choose their role
        RoleDistributionResponse.GroupSummary second = response.groups().get(1);
        assertEquals(List.of("3", "2"), second.members().stream().map(RoleDistributionResponse.Member::studentNumber).toList());
        assertEquals(13.0, second.gradeAverage()); // (14 + 12) / 2
    }

    @Test
    @DisplayName("safeguard: students without an average or without a Student record are still distributed")
    void studentsWithoutAverageSafeguard() {
        // Not expected in practice; checks that the distribution still works instead of failing
        when(enrollmentService.getStudents(1L, "2026/27")).thenReturn(List.of("1", "2", "3"));
        when(preferenceRepository.findByGroupConfigurationIdConfiguration(any())).thenReturn(List.of());
        when(studentRepository.findByNumberStudentIn(any())).thenReturn(List.of(
                student("1", "Ana", 15.0), student("2", "Bruno", null))); // "3" has no Student record

        RoleDistributionResponse response = service.getDistribution(1L);

        // All 3 students are in a group (3 students in groups of 2 gives 1 group of 2 plus 1 student left over)
        assertEquals(1, response.numberOfGroups());
        List<RoleDistributionResponse.Member> members = response.groups().stream()
                .flatMap(group -> group.members().stream()).toList();
        assertEquals(3, members.size());
        // The student without a record appears without name and average
        RoleDistributionResponse.Member unknown = members.stream()
                .filter(member -> member.studentNumber().equals("3")).findFirst().orElseThrow();
        assertNull(unknown.nameStudent());
        assertNull(unknown.gradeAverage());
    }

    @Test
    @DisplayName("safeguard: a group where nobody has an average has a null average")
    void groupWithoutAverages() {
        // Not expected in practice: with no averages there is nothing to calculate, so the group average is null
        when(enrollmentService.getStudents(1L, "2026/27")).thenReturn(List.of("1", "2"));
        when(preferenceRepository.findByGroupConfigurationIdConfiguration(any())).thenReturn(List.of());
        when(studentRepository.findByNumberStudentIn(any())).thenReturn(List.of(
                student("1", "Ana", null), student("2", "Bruno", null)));

        RoleDistributionResponse response = service.getDistribution(1L);

        assertEquals(1, response.numberOfGroups());
        assertNull(response.groups().get(0).gradeAverage());
    }

    @Test
    @DisplayName("getDistribution returns 409 when the unit forms its groups in cold start mode (no roles)")
    void coldStartConfiguration() {
        when(configurationService.getConfiguration(1L))
                .thenReturn(GroupConfiguration.coldStart(assignment, 2));

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.getDistribution(1L));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        // The message names the assignment, since one unit can have assignments in both modes
        assertEquals("O trabalho \"Projeto 1\" forma os grupos em modo cold start, sem roles", e.getReason());
        verifyNoInteractions(enrollmentService);
    }

    @Test
    @DisplayName("getDistribution uses only the students of the unit in the assignment's academic year")
    void studentsOfTheAssignmentYear() {
        // Assignment 3 is "Projeto 1" of SQ in 2025/26: last year's students were 7 and 8
        GroupAssignment lastYear =
                new GroupAssignment(new CurricularUnit(1L, "SQ", "Software Quality"), "2025/26", "Projeto 1", null);
        when(configurationService.getConfiguration(3L))
                .thenReturn(new GroupConfiguration(lastYear, 2, List.of("Leader", "Tester")));
        when(enrollmentService.getStudents(1L, "2025/26")).thenReturn(List.of("7", "8"));
        when(studentRepository.findByNumberStudentIn(any())).thenReturn(List.of(student("7", "Gil", 15.0),
                student("8", "Hugo", 13.0)));

        RoleDistributionResponse response = service.getDistribution(3L);

        // One group with last year's two students; this year's students were never asked for
        assertEquals(List.of("7", "8"), response.groups().get(0).members().stream()
                .map(member -> member.studentNumber()).sorted().toList());
        verify(enrollmentService, never()).getStudents(1L, "2026/27");
    }

    @Test
    @DisplayName("getDistribution returns 400 when the unit has no students")
    void noStudents() {
        when(enrollmentService.getStudents(1L, "2026/27")).thenReturn(List.of());

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.getDistribution(1L));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        // The message uses the unit code (SQ), as in the other group services
        assertEquals("A UC SQ não tem alunos associados para distribuir", e.getReason());
    }

    @Test
    @DisplayName("getDistribution keeps the 404 when the assignment has no configuration")
    void noConfiguration() {
        // The 404 comes from GroupConfigurationService; the service must let it through unchanged
        when(configurationService.getConfiguration(2L))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Sem configuração"));

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.getDistribution(2L));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
        // It stops right away: the students are never loaded
        verifyNoInteractions(enrollmentService);
    }
}
