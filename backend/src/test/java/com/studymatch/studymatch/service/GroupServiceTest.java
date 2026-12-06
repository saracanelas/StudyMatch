package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.RoleDistributionResponse;
import com.studymatch.studymatch.dto.RoleDistributionResponse.GroupSummary;
import com.studymatch.studymatch.dto.RoleDistributionResponse.Member;
import com.studymatch.studymatch.dto.SavedGroupsResponse;
import com.studymatch.studymatch.dto.StudentGroupResponse;
import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.dto.ColdStartDistributionResponse;
import com.studymatch.studymatch.model.Group;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.repository.GroupRepository;
import com.studymatch.studymatch.repository.StudentGroupRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests of {@link GroupService}, with the repositories and the distribution service mocked.
 */
class GroupServiceTest {

    private GroupRepository groupRepository;
    private StudentGroupRepository studentGroupRepository;
    private StudentRepository studentRepository;
    private RoleDistributionService distributionService;
    private EnrollmentService enrollmentService;
    private GroupConfigurationService configurationService;
    private ColdStartDistributionService coldStartService;
    private NotificationService notificationService;
    private GroupAssignmentService assignmentService;
    private GroupService service;

    // Assignment 1: "Projeto 1" of SQ (unit 1) in 2026/27, open
    private final GroupAssignment assignment =
            new GroupAssignment(new CurricularUnit(1L, "SQ", "Software Quality"), "2026/27", "Projeto 1", null);

    @BeforeEach
    void setUp() {
        groupRepository = Mockito.mock(GroupRepository.class);
        studentGroupRepository = Mockito.mock(StudentGroupRepository.class);
        assignmentService = Mockito.mock(GroupAssignmentService.class);
        studentRepository = Mockito.mock(StudentRepository.class);
        distributionService = Mockito.mock(RoleDistributionService.class);
        enrollmentService = Mockito.mock(EnrollmentService.class);
        configurationService = Mockito.mock(GroupConfigurationService.class);
        coldStartService = Mockito.mock(ColdStartDistributionService.class);
        notificationService = Mockito.mock(NotificationService.class);
        service = new GroupService(groupRepository, studentGroupRepository, assignmentService, studentRepository,
                distributionService, enrollmentService, configurationService, coldStartService, notificationService);
        // By default the assignment forms its groups by roles
        when(configurationService.getConfiguration(1L)).thenReturn(new GroupConfiguration(assignment, 2, List.of("Leader", "Tester")));
        when(assignmentService.findAssignment(1L)).thenReturn(assignment);
        when(assignmentService.findEditable(1L)).thenReturn(assignment);
        when(studentRepository.findByNumberStudentIn(any())).thenReturn(List.of(
                student("1", "Ana"), student("2", "Bruno"), student("3", "Carla")));
    }

    private static Student student(String number, String name) {
        return new Student(null, number, name, number + "@x.pt", 2024);
    }

    /**
     * Group 1 of unit 1: Ana (Leader, first choice), Bruno (Tester, second choice) and Carla, left over
     * without a role.
     */
    private Group savedGroup() {
        Group group = new Group(assignment, 1, 14.0);
        group.addMember("1", 16.0, "Leader", 1);
        group.addMember("2", 12.0, "Tester", 2);
        group.addMember("3", 14.0, null, null);
        return group;
    }

    @Test
    @DisplayName("saveGroups saves every group of the distribution, with the roles and the students left over")
    void saveGroups() {
        Member ana = new Member("1", "Ana", 16.0, "Leader", 1);
        Member bruno = new Member("2", "Bruno", 12.0, "Tester", 2);
        Member carla = new Member("3", "Carla", 14.0, null, null);
        when(distributionService.getDistribution(1L)).thenReturn(new RoleDistributionResponse(1L, 3, 2, 1,
                List.of(), List.of(), List.of(new GroupSummary(1, 14.0, List.of(ana, bruno, carla)))));
        when(groupRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        SavedGroupsResponse response = service.saveGroups(1L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Group>> saved = ArgumentCaptor.forClass(List.class);
        verify(groupRepository).saveAll(saved.capture());
        Group group = saved.getValue().get(0);
        assertEquals(1, group.getGroupNumber());
        assertSame(assignment, group.getAssignment());
        assertEquals(List.of("1", "2", "3"), group.getMembers().stream().map(m -> m.getStudentNumber()).toList());
        assertEquals(List.of(0, 1, 2), group.getMembers().stream().map(m -> m.getMemberPosition()).toList());
        // The student left over is saved without a role
        assertNull(group.getMembers().get(2).getRole());
        assertNull(group.getMembers().get(2).getPreferenceRank());
        // The response is what was saved, with the names
        assertEquals(List.of(ana, bruno, carla), response.groups().get(0).members());
        assertNotNull(response.savedAt());
    }

    @Test
    @DisplayName("saveGroups in cold start mode saves the groups of the quiz profiles, with the profile as role")
    void saveGroupsColdStart() {
        when(configurationService.getConfiguration(1L)).thenReturn(GroupConfiguration.coldStart(assignment, 3));
        Member ana = new Member("1", "Ana", null, "LEADER", null);
        Member bruno = new Member("2", "Bruno", null, "CREATIVE", null);
        Member carla = new Member("3", "Carla", null, null, null); // did not answer the quiz
        when(coldStartService.getDistribution(1L)).thenReturn(new ColdStartDistributionResponse(1L, 3, 3, 1,
                List.of("3"), List.of(new GroupSummary(1, null, List.of(ana, bruno, carla)))));
        when(groupRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        SavedGroupsResponse response = service.saveGroups(1L);

        verifyNoInteractions(distributionService);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Group>> saved = ArgumentCaptor.forClass(List.class);
        verify(groupRepository).saveAll(saved.capture());
        assertEquals(Arrays.asList("LEADER", "CREATIVE", null),
                saved.getValue().get(0).getMembers().stream().map(m -> m.getRole()).toList());
        assertEquals(List.of(ana, bruno, carla), response.groups().get(0).members());
    }

    @Test
    @DisplayName("getStudentGroup of a cold start unit never shows the profiles")
    void studentGroupWithoutProfiles() {
        Group group = new Group(assignment, 1, null);
        group.addMember("1", null, "LEADER", null);
        group.addMember("2", null, "CREATIVE", null);
        when(enrollmentService.isEnrolled(1L, "1", "2026/27")).thenReturn(true);
        when(groupRepository.existsByAssignmentIdAssignment(1L)).thenReturn(true);
        when(studentGroupRepository.findByGroupAssignmentIdAssignmentAndStudentNumber(1L, "1"))
                .thenReturn(Optional.of(group.getMembers().get(0)));

        StudentGroupResponse response = service.getStudentGroup(1L, "1");

        // Colleague only has the number and the name: the response has nowhere to put a profile
        assertEquals(List.of(new StudentGroupResponse.Colleague("1", "Ana"), new StudentGroupResponse.Colleague("2", "Bruno")),
                response.members());
    }

    @Test
    @DisplayName("saveGroups returns 409 when the groups were already saved, without running the distribution")
    void saveGroupsTwice() {
        when(groupRepository.existsByAssignmentIdAssignment(1L)).thenReturn(true);

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.saveGroups(1L));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        verifyNoInteractions(distributionService);
        verify(groupRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("saveGroups keeps the error of the distribution (e.g. 400 without students) and saves nothing")
    void saveGroupsDistributionError() {
        when(distributionService.getDistribution(1L))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sem alunos"));

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.saveGroups(1L));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        verify(groupRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("getGroups returns the saved groups with the names, roles and 'no role' as null")
    void getGroups() {
        when(groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(1L)).thenReturn(List.of(savedGroup()));

        SavedGroupsResponse response = service.getGroups(1L);

        assertEquals(1, response.groups().size());
        assertEquals(14.0, response.groups().get(0).gradeAverage());
        assertEquals(List.of(new Member("1", "Ana", 16.0, "Leader", 1), new Member("2", "Bruno", 12.0, "Tester", 2),
                new Member("3", "Carla", 14.0, null, null)), response.groups().get(0).members());
    }

    @Test
    @DisplayName("getGroups hides a member removed from the unit and recalculates the average with the others")
    void getGroupsWithoutInactiveMember() {
        Group group = savedGroup();
        group.getMembers().get(0).setActive(false); // Ana (16.0) was removed from the unit
        when(groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(1L)).thenReturn(List.of(group));

        SavedGroupsResponse response = service.getGroups(1L);

        // The teacher only sees Bruno and Carla
        assertEquals(List.of(new Member("2", "Bruno", 12.0, "Tester", 2), new Member("3", "Carla", 14.0, null, null)),
                response.groups().get(0).members());
        assertEquals(13.0, response.groups().get(0).gradeAverage()); // (12 + 14) / 2, no longer 14.0
    }

    @Test
    @DisplayName("getStudentGroup hides a colleague removed from the unit, and a removed student is in no group")
    void getStudentGroupWithInactiveMember() {
        Group group = savedGroup();
        group.getMembers().get(0).setActive(false); // Ana
        // Bruno, still in the unit, asks for his group
        when(enrollmentService.isEnrolled(1L, "2", "2026/27")).thenReturn(true);
        when(groupRepository.existsByAssignmentIdAssignment(1L)).thenReturn(true);
        when(studentGroupRepository.findByGroupAssignmentIdAssignmentAndStudentNumber(1L, "2"))
                .thenReturn(Optional.of(group.getMembers().get(1)));

        // He sees himself and Carla, but no longer Ana
        assertEquals(List.of(new StudentGroupResponse.Colleague("2", "Bruno"),
                new StudentGroupResponse.Colleague("3", "Carla")), service.getStudentGroup(1L, "2").members());

        // Safeguard: an inactive place is never returned, even if the enrollment were active
        when(enrollmentService.isEnrolled(1L, "1", "2026/27")).thenReturn(true);
        when(studentGroupRepository.findByGroupAssignmentIdAssignmentAndStudentNumber(1L, "1"))
                .thenReturn(Optional.of(group.getMembers().get(0)));
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.getStudentGroup(1L, "1")).getStatusCode());
    }

    @Test
    @DisplayName("getGroups returns an empty list when the groups were not saved yet, and 404 for an assignment that does not exist")
    void getGroupsNotSaved() {
        when(assignmentService.findAssignment(99L))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Trabalho 99 não encontrado"));
        when(groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(1L)).thenReturn(List.of());

        SavedGroupsResponse response = service.getGroups(1L);

        assertTrue(response.groups().isEmpty());
        assertNull(response.savedAt());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.getGroups(99L)).getStatusCode());
    }

    @Test
    @DisplayName("deleteGroups deletes the saved groups, or returns 404 when there are none")
    void deleteGroups() {
        List<Group> groups = List.of(savedGroup());
        when(groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(1L)).thenReturn(groups);
        service.deleteGroups(1L);
        verify(groupRepository).deleteAll(groups);

        when(groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(1L)).thenReturn(List.of());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.deleteGroups(1L)).getStatusCode());
    }

    @Test
    @DisplayName("deleteGroups notifies every active student of the unit")
    void deleteGroupsNotifiesStudents() {
        // Unit 1 has one saved group and three active students
        when(groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(1L)).thenReturn(List.of(savedGroup()));
        when(enrollmentService.getStudents(1L, "2026/27")).thenReturn(List.of("1", "2", "3"));

        service.deleteGroups(1L);

        // The three students are told that the groups of unit 1 were deleted
        verify(notificationService).notifyGroupsDeleted(assignment, List.of("1", "2", "3"));
    }

    @Test
    @DisplayName("deleteGroups with no saved groups returns 404 and notifies nobody")
    void deleteGroupsNotFoundNotifiesNobody() {
        // Unit 1 has no saved groups
        when(groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(1L)).thenReturn(List.of());

        // Nothing to delete: 404, and no student gets a notification about groups that never existed
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.deleteGroups(1L)).getStatusCode());
        verifyNoInteractions(notificationService);
    }

    @Test
    @DisplayName("After deleteGroups the configuration stays and the groups can be formed again with the same preferences")
    void groupsCanBeFormedAgainAfterDelete() {
        // Unit 1 by roles (configuration from setUp) with group 1 already saved
        List<Group> groups = List.of(savedGroup());
        when(groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(1L)).thenReturn(groups);

        service.deleteGroups(1L);

        // Only the groups are deleted: the configuration (and with it the preferences) is never touched
        verify(groupRepository).deleteAll(groups);
        verify(configurationService, never()).deleteConfiguration(anyLong());

        // The unit no longer has saved groups, and the distribution (built from the same preferences)
        // still gives Ana as Leader and Bruno as Tester
        when(groupRepository.existsByAssignmentIdAssignment(1L)).thenReturn(false);
        Member ana = new Member("1", "Ana", 16.0, "Leader", 1);
        Member bruno = new Member("2", "Bruno", 12.0, "Tester", 2);
        Member carla = new Member("3", "Carla", 14.0, null, null);
        when(distributionService.getDistribution(1L)).thenReturn(new RoleDistributionResponse(1L, 3, 2, 1,
                List.of(), List.of(), List.of(new GroupSummary(1, 14.0, List.of(ana, bruno, carla)))));
        when(groupRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        SavedGroupsResponse response = service.saveGroups(1L);

        // Forming the groups again works (no 409) and gives the same group as before
        assertEquals(1, response.groups().size());
        assertEquals("Leader", response.groups().get(0).members().get(0).role());
        assertEquals("Tester", response.groups().get(0).members().get(1).role());
    }

    @Test
    @DisplayName("getStudentGroup returns the group number and every colleague, with names only")
    void getStudentGroup() {
        Group group = savedGroup();
        when(enrollmentService.isEnrolled(1L, "2", "2026/27")).thenReturn(true);
        when(groupRepository.existsByAssignmentIdAssignment(1L)).thenReturn(true);
        when(studentGroupRepository.findByGroupAssignmentIdAssignmentAndStudentNumber(1L, "2"))
                .thenReturn(Optional.of(group.getMembers().get(1)));

        StudentGroupResponse response = service.getStudentGroup(1L, "2");

        assertEquals(1, response.groupNumber());
        assertEquals(List.of(new StudentGroupResponse.Colleague("1", "Ana"),
                new StudentGroupResponse.Colleague("2", "Bruno"),
                new StudentGroupResponse.Colleague("3", "Carla")), response.members());
    }

    @Test
    @DisplayName("getStudentGroup returns 403 for a student who is not in the unit")
    void getStudentGroupNotEnrolled() {
        when(enrollmentService.isEnrolled(1L, "7", "2026/27")).thenReturn(false);

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.getStudentGroup(1L, "7"));

        assertEquals(HttpStatus.FORBIDDEN, e.getStatusCode());
    }

    @Test
    @DisplayName("getStudentGroup returns 404 when the groups were not formed yet or the student is in none")
    void getStudentGroupNotFound() {
        when(enrollmentService.isEnrolled(1L, "2", "2026/27")).thenReturn(true);
        when(groupRepository.existsByAssignmentIdAssignment(1L)).thenReturn(false);
        ResponseStatusException notFormed =
                assertThrows(ResponseStatusException.class, () -> service.getStudentGroup(1L, "2"));
        assertEquals(HttpStatus.NOT_FOUND, notFormed.getStatusCode());
        assertTrue(notFormed.getReason().contains("ainda não foram formados"));

        // Saved, but the student was enrolled after the groups were formed
        when(groupRepository.existsByAssignmentIdAssignment(1L)).thenReturn(true);
        when(studentGroupRepository.findByGroupAssignmentIdAssignmentAndStudentNumber(1L, "2")).thenReturn(Optional.empty());
        ResponseStatusException inNone =
                assertThrows(ResponseStatusException.class, () -> service.getStudentGroup(1L, "2"));
        assertEquals(HttpStatus.NOT_FOUND, inNone.getStatusCode());
        assertTrue(inNone.getReason().contains("não está em nenhum grupo"));
    }

    @Test
    @DisplayName("getStudentGroup returns 400 for an invalid student number")
    void getStudentGroupInvalidNumber() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.getStudentGroup(1L, "a-b"));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
    }

    // ---------- Assignments (issue #115) ----------

    @Test
    @DisplayName("saveGroups marks the assignment GROUPS_FORMED and deleteGroups makes it OPEN again")
    void statusFollowsTheGroups() {
        // The distribution gives one group of Ana and Bruno
        when(distributionService.getDistribution(1L)).thenReturn(new RoleDistributionResponse(1L, 2, 2, 1,
                List.of(), List.of(), List.of(new GroupSummary(1, 14.0, List.of(
                        new Member("1", "Ana", 16.0, "Leader", 1), new Member("2", "Bruno", 12.0, "Tester", 1))))));
        when(groupRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        service.saveGroups(1L);
        // With the groups saved, the assignment no longer takes preferences
        assertEquals(AssignmentStatus.GROUPS_FORMED, assignment.getStatus());

        when(groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(1L)).thenReturn(List.of(savedGroup()));
        service.deleteGroups(1L);
        // Without groups it is open again, to form them once more
        assertEquals(AssignmentStatus.OPEN, assignment.getStatus());
    }

    @Test
    @DisplayName("saveGroups and deleteGroups return 409 when the assignment is archived, changing nothing")
    void archivedGroupsAreReadOnly() {
        // The assignment service refuses to change an archived assignment
        when(assignmentService.findEditable(1L))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "O trabalho está arquivado"));

        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class, () -> service.saveGroups(1L)).getStatusCode());
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class, () -> service.deleteGroups(1L)).getStatusCode());
        // Nothing is formed, saved, deleted or notified
        verifyNoInteractions(distributionService, notificationService);
        verify(groupRepository, never()).saveAll(any());
        verify(groupRepository, never()).deleteAll(any());
    }

    @Test
    @DisplayName("getGroups of an archived assignment still returns its groups (read only)")
    void archivedGroupsCanBeRead() {
        // getGroups only needs the assignment to exist: it does not ask whether it can be changed
        when(groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(1L)).thenReturn(List.of(savedGroup()));

        assertEquals(1, service.getGroups(1L).groups().size());
        verify(assignmentService, never()).findEditable(any());
    }

    @Test
    @DisplayName("getStudentGroup checks the enrollment in the assignment's academic year")
    void studentGroupOfAnotherYear() {
        // Ana was in SQ in 2025/26, not in 2026/27 (the year of the assignment)
        when(enrollmentService.isEnrolled(1L, "1", "2025/26")).thenReturn(true);

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.getStudentGroup(1L, "1"));

        // 403: only the enrollment of the assignment's year counts
        assertEquals(HttpStatus.FORBIDDEN, e.getStatusCode());
        verify(enrollmentService).isEnrolled(1L, "1", "2026/27");
    }
}
