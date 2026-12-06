package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.GroupConfigurationRequest;
import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.GroupFormationMode;
import com.studymatch.studymatch.model.Group;
import com.studymatch.studymatch.repository.GroupConfigurationRepository;
import com.studymatch.studymatch.repository.GroupRepository;
import com.studymatch.studymatch.repository.RolePreferenceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GroupConfigurationServiceTest {

    private GroupConfigurationRepository configurationRepository;
    private GroupAssignmentService assignmentService;
    private RolePreferenceRepository preferenceRepository;
    private EnrollmentService enrollmentService;
    private NotificationService notificationService;
    private GroupRepository groupRepository;
    private GroupConfigurationService service;
    // Assignment 1: "Projeto 1" of SQ (unit 1) in 2026/27, open
    private final GroupAssignment assignment =
            new GroupAssignment(new CurricularUnit(1L, "SQ", "Software Quality"), "2026/27", "Projeto 1", null);

    @BeforeEach
    void setUp() {
        configurationRepository = Mockito.mock(GroupConfigurationRepository.class);
        assignmentService = Mockito.mock(GroupAssignmentService.class);
        preferenceRepository = Mockito.mock(RolePreferenceRepository.class);
        enrollmentService = Mockito.mock(EnrollmentService.class);
        notificationService = Mockito.mock(NotificationService.class);
        groupRepository = Mockito.mock(GroupRepository.class);
        service = new GroupConfigurationService(configurationRepository, assignmentService, preferenceRepository,
                enrollmentService, notificationService, groupRepository);
        when(assignmentService.findAssignment(1L)).thenReturn(assignment);
        when(assignmentService.findEditable(1L)).thenReturn(assignment);
    }

    @Test
    @DisplayName("createConfiguration saves the configuration with trimmed roles")
    void createSaves() {
        when(enrollmentService.countStudents(1L, "2026/27")).thenReturn(2L);
        when(configurationRepository.save(any(GroupConfiguration.class))).thenAnswer(inv -> inv.getArgument(0));

        GroupConfiguration saved = service.createConfiguration(1L,
                new GroupConfigurationRequest(2, List.of(" Líder ", "Programador")));

        assertEquals(1L, saved.getIdUnit());
        assertEquals(2, saved.getNumberOfStudents());
        assertEquals(List.of("Líder", "Programador"), saved.getRoles());
    }

    @Test
    @DisplayName("createConfiguration notifies every student of the unit")
    void createNotifiesStudents() {
        when(enrollmentService.countStudents(1L, "2026/27")).thenReturn(3L);
        when(enrollmentService.getStudents(1L, "2026/27")).thenReturn(List.of("111", "222", "333"));
        when(configurationRepository.save(any(GroupConfiguration.class))).thenAnswer(inv -> inv.getArgument(0));

        service.createConfiguration(1L, new GroupConfigurationRequest(2, List.of("A", "B")));

        verify(notificationService).notifyConfigurationOpened(assignment, List.of("111", "222", "333"));
    }

    @Test
    @DisplayName("createConfiguration in cold start mode saves it without roles and tells the students about the quiz")
    void createColdStart() {
        when(enrollmentService.countStudents(1L, "2026/27")).thenReturn(3L);
        when(enrollmentService.getStudents(1L, "2026/27")).thenReturn(List.of("111", "222", "333"));
        when(configurationRepository.save(any(GroupConfiguration.class))).thenAnswer(inv -> inv.getArgument(0));

        GroupConfiguration saved = service.createConfiguration(1L,
                new GroupConfigurationRequest(3, null, GroupFormationMode.COLD_START));

        assertEquals(GroupFormationMode.COLD_START, saved.getMode());
        assertTrue(saved.isColdStart());
        assertEquals(3, saved.getNumberOfStudents());
        assertEquals(List.of(), saved.getRoles());
        verify(notificationService).notifyColdStartOpened(assignment, List.of("111", "222", "333"));
        verify(notificationService, never()).notifyConfigurationOpened(any(), any());
    }

    @Test
    @DisplayName("createConfiguration without a mode uses roles, as before")
    void createWithoutModeUsesRoles() {
        when(enrollmentService.countStudents(1L, "2026/27")).thenReturn(2L);
        when(configurationRepository.save(any(GroupConfiguration.class))).thenAnswer(inv -> inv.getArgument(0));

        GroupConfiguration saved = service.createConfiguration(1L, new GroupConfigurationRequest(2, List.of("A", "B")));

        assertEquals(GroupFormationMode.ROLES, saved.getMode());
        assertFalse(saved.isColdStart());
    }

    @Test
    @DisplayName("createConfiguration accepts groups exactly as big as the number of students of the unit")
    void createWithAsManyStudentsAsTheGroup() {
        when(enrollmentService.countStudents(1L, "2026/27")).thenReturn(3L);
        when(configurationRepository.save(any(GroupConfiguration.class))).thenAnswer(inv -> inv.getArgument(0));

        assertDoesNotThrow(() -> service.createConfiguration(1L,
                new GroupConfigurationRequest(3, List.of("A", "B", "C"))));
    }

    @Test
    @DisplayName("createConfiguration returns 400 when the unit has fewer students than one group")
    void createWithTooFewStudentsInUnit() {
        when(enrollmentService.countStudents(1L, "2026/27")).thenReturn(2L);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.createConfiguration(1L, new GroupConfigurationRequest(3, List.of("A", "B", "C"))));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        assertEquals("A UC SQ tem 2 aluno(s) associado(s); não é possível formar grupos de 3 alunos", e.getReason());
        verify(configurationRepository, never()).save(any());
        verifyNoInteractions(notificationService);
    }

    @Test
    @DisplayName("createConfiguration returns 400 when the unit has no students")
    void createWithoutStudents() {
        when(enrollmentService.countStudents(1L, "2026/27")).thenReturn(0L);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.createConfiguration(1L, new GroupConfigurationRequest(2, List.of("A", "B"))));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        verify(configurationRepository, never()).save(any());
    }

    @Test
    @DisplayName("createConfiguration returns 409 when the assignment already has a configuration (it is final)")
    void createConflict() {
        when(configurationRepository.existsByAssignmentIdAssignment(1L)).thenReturn(true);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.createConfiguration(1L, new GroupConfigurationRequest(2, List.of("A", "B"))));
        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        // Since issue #104 the teacher deletes the configuration themselves, so the message says how to change it
        assertTrue(e.getReason().contains("elimine-a e crie uma nova"));
        verify(configurationRepository, never()).save(any());
    }

    @Test
    @DisplayName("createConfiguration returns 404 when the assignment does not exist")
    void createAssignmentNotFound() {
        // The 404 comes from the assignment service and goes through unchanged
        when(assignmentService.findEditable(9L)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Sem trabalho"));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.createConfiguration(9L, new GroupConfigurationRequest(2, List.of("A", "B"))));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    @DisplayName("deleteConfiguration deletes every answer and then the configuration")
    void deleteRemovesAnswersAndConfiguration() {
        GroupConfiguration existing = new GroupConfiguration(assignment, 2, List.of("A", "B"));
        when(configurationRepository.findByAssignmentIdAssignment(1L)).thenReturn(Optional.of(existing));

        service.deleteConfiguration(1L);

        InOrder inOrder = inOrder(preferenceRepository, configurationRepository);
        inOrder.verify(preferenceRepository).deleteByGroupConfigurationIdConfiguration(existing.getIdConfiguration());
        inOrder.verify(configurationRepository).delete(existing);
    }

    @Test
    @DisplayName("deleteConfiguration also deletes the groups saved with the old configuration")
    void deleteRemovesSavedGroups() {
        GroupConfiguration existing = new GroupConfiguration(assignment, 2, List.of("A", "B"));
        List<Group> saved = List.of(new Group(assignment, 1, 15.0), new Group(assignment, 2, 14.0));
        when(configurationRepository.findByAssignmentIdAssignment(1L)).thenReturn(Optional.of(existing));
        when(groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(1L)).thenReturn(saved);

        service.deleteConfiguration(1L);

        verify(groupRepository).deleteAll(saved);
    }

    @Test
    @DisplayName("deleteConfiguration notifies every active student of the unit")
    void deleteNotifiesStudents() {
        // Unit 1 has a configuration by roles and three active students
        GroupConfiguration existing = new GroupConfiguration(assignment, 2, List.of("A", "B"));
        when(configurationRepository.findByAssignmentIdAssignment(1L)).thenReturn(Optional.of(existing));
        when(enrollmentService.getStudents(1L, "2026/27")).thenReturn(List.of("111", "222", "333"));

        service.deleteConfiguration(1L);

        // The three students are told that the configuration (with the preferences and groups) was deleted
        verify(notificationService).notifyConfigurationDeleted(assignment, List.of("111", "222", "333"));
    }

    @Test
    @DisplayName("countPreferences returns how many students submitted preferences for the configuration")
    void countPreferences() {
        // Unit 1 has a configuration; 4 students already ranked its roles
        GroupConfiguration existing = new GroupConfiguration(assignment, 2, List.of("A", "B"));
        when(configurationRepository.findByAssignmentIdAssignment(1L)).thenReturn(Optional.of(existing));
        when(preferenceRepository.countByGroupConfigurationIdConfiguration(existing.getIdConfiguration())).thenReturn(4L);

        // The count is the one of this configuration's preferences
        assertEquals(4L, service.countPreferences(1L));
    }

    @Test
    @DisplayName("countPreferences returns 404 when the assignment has no configuration")
    void countPreferencesNotFound() {
        // Unit 1 exists but has no configuration
        when(configurationRepository.findByAssignmentIdAssignment(1L)).thenReturn(Optional.empty());

        // There is nothing to count: 404, and the preferences are never queried
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.countPreferences(1L));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
        verify(preferenceRepository, never()).countByGroupConfigurationIdConfiguration(any());
    }

    @Test
    @DisplayName("deleteConfiguration returns 404 when the assignment has no configuration")
    void deleteNotFound() {
        when(configurationRepository.findByAssignmentIdAssignment(1L)).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.deleteConfiguration(1L));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
        verify(configurationRepository, never()).delete(any());
        verifyNoInteractions(notificationService);
    }

    // ---------- Assignments (issue #115) ----------

    @Test
    @DisplayName("createConfiguration counts and notifies only the students of the assignment's academic year")
    void createUsesTheAssignmentYear() {
        // Assignment 2 is "Projeto 1" of SQ last year (2025/26), still editable in this test
        GroupAssignment lastYear =
                new GroupAssignment(new CurricularUnit(1L, "SQ", "Software Quality"), "2025/26", "Projeto 1", null);
        when(assignmentService.findEditable(2L)).thenReturn(lastYear);
        when(enrollmentService.countStudents(1L, "2025/26")).thenReturn(2L);
        when(enrollmentService.getStudents(1L, "2025/26")).thenReturn(List.of("777", "888"));
        when(configurationRepository.save(any(GroupConfiguration.class))).thenAnswer(inv -> inv.getArgument(0));

        service.createConfiguration(2L, new GroupConfigurationRequest(2, List.of("A", "B")));

        // Last year's students are the ones counted and notified; this year's are never asked for
        verify(notificationService).notifyConfigurationOpened(lastYear, List.of("777", "888"));
        verify(enrollmentService, never()).countStudents(1L, "2026/27");
    }

    @Test
    @DisplayName("createConfiguration and deleteConfiguration return 409 when the assignment is archived")
    void archivedAssignmentIsReadOnly() {
        // The assignment service refuses to change an archived assignment
        when(assignmentService.findEditable(1L))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "O trabalho está arquivado"));

        // Neither creating nor deleting goes through
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class, () -> service.createConfiguration(1L,
                new GroupConfigurationRequest(2, List.of("A", "B")))).getStatusCode());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.deleteConfiguration(1L)).getStatusCode());
        // Nothing is saved, deleted or notified
        verify(configurationRepository, never()).save(any());
        verify(configurationRepository, never()).delete(any());
        verifyNoInteractions(notificationService);
    }

    @Test
    @DisplayName("deleteConfiguration makes an assignment with groups open again")
    void deleteReopensAssignment() {
        // The groups of "Projeto 1" were formed with this configuration
        assignment.setStatus(AssignmentStatus.GROUPS_FORMED);
        when(configurationRepository.findByAssignmentIdAssignment(1L))
                .thenReturn(Optional.of(new GroupConfiguration(assignment, 2, List.of("A", "B"))));

        service.deleteConfiguration(1L);

        // Without configuration nor groups, the assignment is open for a new configuration
        assertEquals(AssignmentStatus.OPEN, assignment.getStatus());
    }

    @Test
    @DisplayName("getConfiguration returns 404 naming the assignment when it has no configuration")
    void getConfigurationNotFound() {
        when(configurationRepository.findByAssignmentIdAssignment(1L)).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.getConfiguration(1L));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
        assertEquals("O trabalho \"Projeto 1\" ainda não tem configuração de grupos", e.getReason());
    }
}
