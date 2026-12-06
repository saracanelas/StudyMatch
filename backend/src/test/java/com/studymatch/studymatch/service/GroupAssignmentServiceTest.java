package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.GroupAssignmentRequest;
import com.studymatch.studymatch.dto.GroupAssignmentResponse;
import com.studymatch.studymatch.dto.GroupAssignmentUpdateRequest;
import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.GroupFormationMode;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.GroupAssignmentRepository;
import com.studymatch.studymatch.repository.GroupConfigurationRepository;
import com.studymatch.studymatch.repository.GroupRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests of {@link GroupAssignmentService} (issue #115), with the repositories mocked.
 */
class GroupAssignmentServiceTest {

    private static final String YEAR = AcademicYears.current();
    private static final String LAST_YEAR = AcademicYears.previous(YEAR);

    private GroupAssignmentRepository assignmentRepository;
    private CurricularUnitRepository unitRepository;
    private TeacherRepository teacherRepository;
    private GroupConfigurationRepository configurationRepository;
    private GroupRepository groupRepository;
    private EnrollmentService enrollmentService;
    private GroupAssignmentService service;

    private final CurricularUnit sq = new CurricularUnit(1L, "SQ", "Software Quality");
    private final CurricularUnit es = new CurricularUnit(2L, "ES", "Engenharia de Software");

    @BeforeEach
    void setUp() {
        assignmentRepository = Mockito.mock(GroupAssignmentRepository.class);
        unitRepository = Mockito.mock(CurricularUnitRepository.class);
        teacherRepository = Mockito.mock(TeacherRepository.class);
        configurationRepository = Mockito.mock(GroupConfigurationRepository.class);
        groupRepository = Mockito.mock(GroupRepository.class);
        enrollmentService = Mockito.mock(EnrollmentService.class);
        service = new GroupAssignmentService(assignmentRepository, unitRepository, teacherRepository,
                configurationRepository, groupRepository, enrollmentService);
        when(unitRepository.findById(1L)).thenReturn(Optional.of(sq));
        when(assignmentRepository.save(any(GroupAssignment.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    /** An assignment with the given id, as if it had been saved; findById finds it. */
    private GroupAssignment assignment(long id, CurricularUnit unit, String year, String name) {
        GroupAssignment assignment = new GroupAssignment(unit, year, name, null);
        ReflectionTestUtils.setField(assignment, "idAssignment", id);
        when(assignmentRepository.findById(id)).thenReturn(Optional.of(assignment));
        return assignment;
    }

    private static List<String> names(List<GroupAssignmentResponse> responses) {
        return responses.stream().map(GroupAssignmentResponse::name).toList();
    }

    // ---------- getAssignments ----------

    @Test
    @DisplayName("getAssignments returns this year's assignments; the archived ones only with includeArchived")
    void currentAndArchived() {
        // SQ has "Projeto 1" and "Projeto 2" this year (the second archived by hand) and "Antigo" last year
        GroupAssignment projeto1 = assignment(1, sq, YEAR, "Projeto 1");
        GroupAssignment projeto2 = assignment(2, sq, YEAR, "Projeto 2");
        projeto2.setStatus(AssignmentStatus.ARCHIVED);
        GroupAssignment old = assignment(3, sq, LAST_YEAR, "Antigo");
        when(assignmentRepository.findByCurricularUnitIdUnitOrderByAcademicYearDescCreatedAtAscIdAssignmentAsc(1L))
                .thenReturn(List.of(projeto1, projeto2, old));

        // Without archived: only the open one of this year
        assertEquals(List.of("Projeto 1"), names(service.getAssignments(1L, false)));
        // With archived: all three; last year's is ARCHIVED even though it was never archived by hand
        List<GroupAssignmentResponse> all = service.getAssignments(1L, true);
        assertEquals(List.of("Projeto 1", "Projeto 2", "Antigo"), names(all));
        assertEquals(List.of(AssignmentStatus.OPEN, AssignmentStatus.ARCHIVED, AssignmentStatus.ARCHIVED),
                all.stream().map(GroupAssignmentResponse::status).toList());
    }

    @Test
    @DisplayName("getAssignments returns 404 for a unit that does not exist")
    void unknownUnit() {
        // Unit 9 is not in the repository
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.getAssignments(9L, true));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
        assertEquals("UC 9 não encontrada", e.getReason());
    }

    @Test
    @DisplayName("The response has the mode, group size and number of groups of the assignment")
    void responseWithConfigurationAndGroups() {
        // "Projeto 1" has a configuration by roles in groups of 4, and 3 groups saved
        GroupAssignment projeto1 = assignment(1, sq, YEAR, "Projeto 1");
        when(configurationRepository.findByAssignmentIdAssignment(1L))
                .thenReturn(Optional.of(new GroupConfiguration(projeto1, 4, List.of("A", "B", "C", "D"))));
        when(groupRepository.countByAssignmentIdAssignment(1L)).thenReturn(3L);

        GroupAssignmentResponse response = service.getAssignment(1L);

        // The teacher sees everything of the assignment in the list
        assertEquals(GroupFormationMode.ROLES, response.mode());
        assertEquals(4, response.groupSize());
        assertEquals(3, response.numberOfGroups());
        assertEquals("SQ", response.codeUnit());
        assertEquals(YEAR, response.academicYear());
    }

    // ---------- createAssignment ----------

    @Test
    @DisplayName("createAssignment saves the trimmed name in the current year, with the teacher who created it")
    void create() {
        // Teacher 7 (Rui) creates " Projeto 1 " in SQ
        Teacher rui = new Teacher(7L, "Rui", "rui@studymatch.pt");
        when(teacherRepository.findById(7L)).thenReturn(Optional.of(rui));

        GroupAssignmentResponse response = service.createAssignment(1L, new GroupAssignmentRequest(" Projeto 1 "), 7L);

        // Saved without the spaces, in this year, open and without configuration nor groups
        assertEquals("Projeto 1", response.name());
        assertEquals(YEAR, response.academicYear());
        assertEquals(AssignmentStatus.OPEN, response.status());
        assertEquals("Rui", response.createdBy());
        assertNull(response.mode());
        assertEquals(0, response.numberOfGroups());
    }

    @Test
    @DisplayName("createAssignment returns 409 when the unit already has an assignment with that name this year")
    void createDuplicate() {
        // SQ already has "projeto 1" this year (the check ignores case)
        when(assignmentRepository.existsByCurricularUnitIdUnitAndAcademicYearAndNameIgnoreCase(1L, YEAR, "Projeto 1"))
                .thenReturn(true);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.createAssignment(1L, new GroupAssignmentRequest("Projeto 1"), 7L));

        // 409 with a message for the teacher, and nothing saved
        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        assertEquals("A UC SQ já tem um trabalho \"Projeto 1\" em " + YEAR, e.getReason());
        verify(assignmentRepository, never()).save(any());
    }

    // ---------- updateAssignment ----------

    @Test
    @DisplayName("updateAssignment renames the assignment and archives it")
    void renameAndArchive() {
        // "Projeto 1" of SQ this year
        GroupAssignment projeto1 = assignment(1, sq, YEAR, "Projeto 1");

        // Renamed (trimmed) ...
        assertEquals("Projeto Final", service.updateAssignment(1L,
                new GroupAssignmentUpdateRequest(" Projeto Final ", null)).name());
        // ... and then archived
        assertEquals(AssignmentStatus.ARCHIVED, service.updateAssignment(1L,
                new GroupAssignmentUpdateRequest(null, AssignmentStatus.ARCHIVED)).status());
        assertEquals(AssignmentStatus.ARCHIVED, projeto1.getStatus());
    }

    @Test
    @DisplayName("updateAssignment accepts the same name with other capitals, but not the name of another assignment")
    void renameChecksTheName() {
        // SQ has "Projeto 1" and "Projeto 2" this year
        assignment(1, sq, YEAR, "Projeto 1");
        when(assignmentRepository.existsByCurricularUnitIdUnitAndAcademicYearAndNameIgnoreCase(1L, YEAR, "Projeto 2"))
                .thenReturn(true);

        // Only changing capitals does not look for a conflict with itself
        assertEquals("PROJETO 1", service.updateAssignment(1L, new GroupAssignmentUpdateRequest("PROJETO 1", null)).name());
        // Taking the name of "Projeto 2" is refused
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.updateAssignment(1L, new GroupAssignmentUpdateRequest("Projeto 2", null))).getStatusCode());
    }

    @Test
    @DisplayName("updateAssignment returns 400 without changes or when asked for a status other than archived")
    void invalidUpdates() {
        // Nothing to change
        ResponseStatusException empty = assertThrows(ResponseStatusException.class,
                () -> service.updateAssignment(1L, new GroupAssignmentUpdateRequest(null, null)));
        assertEquals(HttpStatus.BAD_REQUEST, empty.getStatusCode());
        assertEquals("Indique o novo nome ou arquive o trabalho", empty.getReason());
        // An assignment cannot be opened again nor marked as having groups by hand
        ResponseStatusException open = assertThrows(ResponseStatusException.class,
                () -> service.updateAssignment(1L, new GroupAssignmentUpdateRequest(null, AssignmentStatus.OPEN)));
        assertEquals(HttpStatus.BAD_REQUEST, open.getStatusCode());
        assertEquals("O estado de um trabalho só pode ser mudado para arquivado", open.getReason());
    }

    @Test
    @DisplayName("An archived assignment, or one of last year, can no longer be changed (409)")
    void archivedIsReadOnly() {
        // "Projeto 1" archived this year, and "Antigo" of last year
        assignment(1, sq, YEAR, "Projeto 1").setStatus(AssignmentStatus.ARCHIVED);
        GroupAssignment old = assignment(3, sq, LAST_YEAR, "Antigo");

        // Renaming either one is refused with the message for the teacher
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.updateAssignment(1L, new GroupAssignmentUpdateRequest("Outro", null)));
        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        assertEquals("O trabalho \"Projeto 1\" (" + YEAR + ") está arquivado e só pode ser consultado", e.getReason());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.findEditable(3L)).getStatusCode());
        // The old one keeps its name
        assertEquals("Antigo", old.getName());
    }

    @Test
    @DisplayName("findAssignment returns 404 for an assignment that does not exist")
    void assignmentNotFound() {
        // Assignment 99 is not in the repository
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.findAssignment(99L));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
        assertEquals("Trabalho 99 não encontrado", e.getReason());
    }

    // ---------- getStudentAssignments ----------

    @Test
    @DisplayName("getStudentAssignments returns the configured, not archived assignments of the student's units this year")
    void studentAssignments() {
        // The student takes SQ and ES this year
        when(enrollmentService.getUnitsOf("12345", YEAR)).thenReturn(List.of(sq, es));
        // SQ: "Projeto 1" by roles, "Projeto 2" without configuration, "Projeto 3" archived
        GroupAssignment projeto1 = assignment(1, sq, YEAR, "Projeto 1");
        GroupAssignment projeto2 = assignment(2, sq, YEAR, "Projeto 2");
        GroupAssignment projeto3 = assignment(3, sq, YEAR, "Projeto 3");
        projeto3.setStatus(AssignmentStatus.ARCHIVED);
        // ES: "Cold" in cold start
        GroupAssignment cold = assignment(4, es, YEAR, "Cold");
        when(assignmentRepository.findByCurricularUnitIdUnitAndAcademicYearOrderByCreatedAtAscIdAssignmentAsc(1L, YEAR))
                .thenReturn(List.of(projeto1, projeto2, projeto3));
        when(assignmentRepository.findByCurricularUnitIdUnitAndAcademicYearOrderByCreatedAtAscIdAssignmentAsc(2L, YEAR))
                .thenReturn(List.of(cold));
        when(configurationRepository.findByAssignmentIdAssignment(1L))
                .thenReturn(Optional.of(new GroupConfiguration(projeto1, 2, List.of("A", "B"))));
        when(configurationRepository.findByAssignmentIdAssignment(3L))
                .thenReturn(Optional.of(new GroupConfiguration(projeto3, 2, List.of("A", "B"))));
        when(configurationRepository.findByAssignmentIdAssignment(4L))
                .thenReturn(Optional.of(GroupConfiguration.coldStart(cold, 3)));

        // Without mode ("My group" page): ES first (units by code), then SQ; no unconfigured nor archived ones
        assertEquals(List.of("Cold", "Projeto 1"), names(service.getStudentAssignments("12345", null)));
        // With ROLES (preferences page): only the ones with roles to rank
        assertEquals(List.of("Projeto 1"), names(service.getStudentAssignments("12345", GroupFormationMode.ROLES)));
    }
}
