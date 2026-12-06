package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.TeacherRequest;
import com.studymatch.studymatch.dto.TeacherResponse;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.Admin;
import com.studymatch.studymatch.repository.AdminRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.studymatch.studymatch.dto.CurricularUnitResponse;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import java.util.Arrays;
import java.util.Set;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class TeacherServiceTest {

    private TeacherRepository teacherRepository;
    private CurricularUnitRepository unitRepository;
    private AdminRepository adminRepository;
    private StudentRepository studentRepository;
    private TeacherService service;
    private static final String PASSWORD = "Password123";

    @BeforeEach
    void setUp() {
        teacherRepository = Mockito.mock(TeacherRepository.class);
        unitRepository = Mockito.mock(CurricularUnitRepository.class);
        adminRepository = Mockito.mock(AdminRepository.class);
        studentRepository = Mockito.mock(StudentRepository.class);
        // The real e-mail check, over the mocked repositories of the three kinds of account
        service = new TeacherService(teacherRepository, unitRepository,
                new AccountEmails(adminRepository, teacherRepository, studentRepository));
        when(teacherRepository.save(any(Teacher.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    // ... (request(...) e teacher(...) ficam como estavam) ...

    private static CurricularUnit unit(Long id, String code) {
        return new CurricularUnit(id, code, "Unit " + code);
    }

    private static List<Long> unitIdsOf(TeacherResponse response) {
        return response.curricularUnits().stream().map(CurricularUnitResponse::idUnit).toList();
    }

    private static TeacherRequest request(String name, String email) {
        return new TeacherRequest(name, email, null, PASSWORD);
    }

    private static Teacher teacher(Long id, String name, String email) {
        return new Teacher(id, name, email);
    }

    @Test
    @DisplayName("getAllTeachers returns the repository content as responses")
    void getAll() {
        when(teacherRepository.findAll()).thenReturn(List.of(
                teacher(1L, "Rui", "rui@x.pt"),
                teacher(2L, "Rita", "rita@x.pt")));

        assertEquals(List.of(
                        new TeacherResponse(1L, "Rui", "rui@x.pt"),
                        new TeacherResponse(2L, "Rita", "rita@x.pt")),
                service.getAllTeachers());
    }

    @Test
    @DisplayName("getTeacherById returns the teacher, or 404 when it does not exist")
    void getById() {
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(teacher(1L, "Rui", "rui@x.pt")));
        when(teacherRepository.findById(99L)).thenReturn(Optional.empty());

        assertEquals(new TeacherResponse(1L, "Rui", "rui@x.pt"), service.getTeacherById(1L));
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.getTeacherById(99L));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    @DisplayName("createTeacher trims the data, lowercases the e-mail and starts without id")
    void createTeacher() {
        TeacherResponse created = service.createTeacher(request(" Rui Silva ", " Rui@StudyMatch.pt "));

        assertNull(created.idTeacher());
        assertEquals("Rui Silva", created.nameTeacher());
        assertEquals("rui@studymatch.pt", created.emailTeacher());
        verify(teacherRepository).findByEmailTeacher("rui@studymatch.pt");
    }

    @Test
    @DisplayName("createTeacher refuses an e-mail already in use (409)")
    void createDuplicateEmail() {
        when(teacherRepository.findByEmailTeacher("rui@x.pt")).thenReturn(teacher(5L, "Other", "rui@x.pt"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.createTeacher(request("Rui", "rui@x.pt")));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(teacherRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateTeacher changes the data and keeps its own e-mail")
    void updateTeacher() {
        Teacher stored = teacher(1L, "Rui", "rui@x.pt");
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(stored));
        when(teacherRepository.findByEmailTeacher("rui@x.pt")).thenReturn(stored);

        TeacherResponse result = service.updateTeacher(1L, request("Rui Silva", "rui@x.pt"));

        assertEquals(new TeacherResponse(1L, "Rui Silva", "rui@x.pt"), result);
        assertEquals("Rui Silva", stored.getNameTeacher());
    }

    @Test
    @DisplayName("updateTeacher refuses an e-mail used by another teacher and 404s for a missing teacher")
    void updateErrors() {
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(teacher(1L, "Rui", "rui@x.pt")));
        when(teacherRepository.findByEmailTeacher("rita@x.pt")).thenReturn(teacher(2L, "Rita", "rita@x.pt"));
        when(teacherRepository.findById(99L)).thenReturn(Optional.empty());

        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.updateTeacher(1L, request("Rui", "rita@x.pt"))).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> service.updateTeacher(99L, request("Rui", "rui@x.pt"))).getStatusCode());
    }

    @Test
    @DisplayName("createTeacher with unitIds saves the teacher already teaching those units")
    void createTeacherWithUnitIds() {
        CurricularUnit u1 = unit(1L, "U1");
        CurricularUnit u2 = unit(2L, "U2");
        when(unitRepository.findAllById(Set.of(1L, 2L))).thenReturn(List.of(u1, u2));

        TeacherResponse result = service.createTeacher(new TeacherRequest("Rui", "rui@x.pt", List.of(1L, 2L), PASSWORD));

        assertEquals(List.of(1L, 2L), unitIdsOf(result));
        verify(teacherRepository).save(argThat(t -> t.getCurricularUnits().equals(List.of(u1, u2))));
    }

    @Test
    @DisplayName("createTeacher with an unknown unit throws 404 and does not save the teacher")
    void createTeacherUnknownUnitSavesNothing() {
        when(unitRepository.findAllById(Set.of(1L, 2L))).thenReturn(List.of(unit(1L, "U1"))); // 2 was not found

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.createTeacher(new TeacherRequest("Rui", "rui@x.pt", List.of(1L, 2L), PASSWORD)));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(teacherRepository, never()).save(any());
    }

    @Test
    @DisplayName("createTeacher with a null unit id throws 400 and does not save the teacher")
    void createTeacherNullUnitIdSavesNothing() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.createTeacher(new TeacherRequest("Rui", "rui@x.pt", Arrays.asList(1L, null), PASSWORD)));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(teacherRepository, never()).save(any());
        verifyNoInteractions(unitRepository);
    }

    @Test
    @DisplayName("createTeacher with a taken e-mail throws 409 before looking up the units")
    void createTeacherConflictDoesNotLookUpUnits() {
        when(teacherRepository.findByEmailTeacher("rui@x.pt")).thenReturn(teacher(5L, "Other", "rui@x.pt"));

        assertThrows(ResponseStatusException.class,
                () -> service.createTeacher(new TeacherRequest("Rui", "rui@x.pt", List.of(1L), PASSWORD)));

        verify(teacherRepository, never()).save(any());
        verifyNoInteractions(unitRepository);
    }

    @Test
    @DisplayName("updateTeacher without unitIds leaves the units untouched")
    void updateTeacherWithoutUnitIdsKeepsUnits() {
        Teacher stored = teacher(1L, "Rui", "rui@x.pt");
        CurricularUnit u1 = unit(1L, "U1");
        stored.getCurricularUnits().add(u1);
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(stored));

        service.updateTeacher(1L, new TeacherRequest("Rui Silva", "rui@x.pt", null));

        assertEquals(List.of(u1), stored.getCurricularUnits());
        verifyNoInteractions(unitRepository);
    }

    @Test
    @DisplayName("updateTeacher with unitIds changes name, e-mail and units in a single call")
    void updateTeacherWithUnitIdsReplacesUnits() {
        Teacher stored = teacher(1L, "Rui", "rui@x.pt");
        CurricularUnit u1 = unit(1L, "U1");
        CurricularUnit u2 = unit(2L, "U2");
        stored.getCurricularUnits().add(u1);
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(stored));
        when(unitRepository.findAllById(Set.of(2L))).thenReturn(List.of(u2));

        TeacherResponse result = service.updateTeacher(1L, new TeacherRequest("Rui Silva", "RUI.S@x.pt", List.of(2L)));

        assertEquals("Rui Silva", result.nameTeacher());
        assertEquals("rui.s@x.pt", result.emailTeacher());
        assertEquals(List.of(u2), stored.getCurricularUnits());
        assertEquals(List.of(2L), unitIdsOf(result));
    }

    @Test
    @DisplayName("updateTeacher with an empty unitIds list removes every unit")
    void updateTeacherWithEmptyUnitIdsRemovesAll() {
        Teacher stored = teacher(1L, "Rui", "rui@x.pt");
        stored.getCurricularUnits().add(unit(1L, "U1"));
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(stored));

        TeacherResponse result = service.updateTeacher(1L, new TeacherRequest("Rui", "rui@x.pt", List.of()));

        assertTrue(stored.getCurricularUnits().isEmpty());
        assertTrue(result.curricularUnits().isEmpty());
    }

    @Test
    @DisplayName("updateTeacher with an unknown unit throws 404 and leaves name, e-mail and units unchanged")
    void updateTeacherUnknownUnitChangesNothing() {
        Teacher stored = teacher(1L, "Rui", "rui@x.pt");
        CurricularUnit u1 = unit(1L, "U1");
        stored.getCurricularUnits().add(u1);
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(stored));
        when(unitRepository.findAllById(Set.of(2L, 3L))).thenReturn(List.of(unit(2L, "U2"))); // 3 was not found

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.updateTeacher(1L, new TeacherRequest("Rui Silva", "novo@x.pt", List.of(2L, 3L))));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        assertEquals("Rui", stored.getNameTeacher());
        assertEquals("rui@x.pt", stored.getEmailTeacher());
        assertEquals(List.of(u1), stored.getCurricularUnits());
    }

    @Test
    @DisplayName("updateTeacher with a null unit id throws 400 and leaves the teacher unchanged")
    void updateTeacherNullUnitIdChangesNothing() {
        Teacher stored = teacher(1L, "Rui", "rui@x.pt");
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(stored));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.updateTeacher(1L, new TeacherRequest("Rui Silva", "rui@x.pt", Arrays.asList(1L, null))));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals("Rui", stored.getNameTeacher());
        verifyNoInteractions(unitRepository);
    }

    @Test
    @DisplayName("updateTeacher with an e-mail taken by another teacher throws 409 and does not touch the units")
    void updateTeacherConflictDoesNotTouchUnits() {
        Teacher stored = teacher(1L, "Rui", "rui@x.pt");
        CurricularUnit u1 = unit(1L, "U1");
        stored.getCurricularUnits().add(u1);
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(stored));
        when(teacherRepository.findByEmailTeacher("rita@x.pt")).thenReturn(teacher(2L, "Rita", "rita@x.pt"));

        assertThrows(ResponseStatusException.class,
                () -> service.updateTeacher(1L, new TeacherRequest("Rui", "rita@x.pt", List.of())));

        assertEquals("Rui", stored.getNameTeacher());
        assertEquals(List.of(u1), stored.getCurricularUnits());
        verifyNoInteractions(unitRepository);
    }

    // ---- getTeacherUnits ----

    @Test
    @DisplayName("getTeacherUnits returns the units of the teacher, or 404 when the teacher does not exist")
    void getTeacherUnits() {
        Teacher t = teacher(1L, "Rui", "rui@x.pt");
        CurricularUnit u1 = unit(1L, "U1");
        t.getCurricularUnits().add(u1);
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(t));
        when(teacherRepository.findById(99L)).thenReturn(Optional.empty());

        assertEquals(List.of(CurricularUnitResponse.from(u1)), service.getTeacherUnits(1L));
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> service.getTeacherUnits(99L)).getStatusCode());
    }

    // ---- setTeacherUnits ----

    @Test
    @DisplayName("setTeacherUnits associates the wanted units with the teacher")
    void setUnitsAddsNewUnits() {
        Teacher t = teacher(1L, "Rui", "rui@x.pt");
        CurricularUnit u1 = unit(1L, "U1");
        CurricularUnit u2 = unit(2L, "U2");
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(t));
        when(unitRepository.findAllById(Set.of(1L, 2L))).thenReturn(List.of(u1, u2));

        TeacherResponse result = service.setTeacherUnits(1L, List.of(1L, 2L));

        assertEquals(List.of(u1, u2), t.getCurricularUnits());
        assertEquals(List.of(1L, 2L), unitIdsOf(result));
    }

    @Test
    @DisplayName("setTeacherUnits removes the units no longer wanted and keeps the others without duplicating them")
    void setUnitsReplacesUnits() {
        Teacher t = teacher(1L, "Rui", "rui@x.pt");
        CurricularUnit u1 = unit(1L, "U1");
        CurricularUnit u2 = unit(2L, "U2");
        CurricularUnit u3 = unit(3L, "U3");
        t.getCurricularUnits().add(u1);
        t.getCurricularUnits().add(u2);
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(t));
        when(unitRepository.findAllById(Set.of(2L, 3L))).thenReturn(List.of(u2, u3));

        TeacherResponse result = service.setTeacherUnits(1L, List.of(2L, 3L));

        assertEquals(List.of(u2, u3), t.getCurricularUnits());
        assertEquals(List.of(2L, 3L), unitIdsOf(result));
    }

    @Test
    @DisplayName("setTeacherUnits counts a repeated id once, so there are no duplicated associations")
    void setUnitsIgnoresRepeatedIds() {
        Teacher t = teacher(1L, "Rui", "rui@x.pt");
        CurricularUnit u1 = unit(1L, "U1");
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(t));
        when(unitRepository.findAllById(Set.of(1L))).thenReturn(List.of(u1));

        service.setTeacherUnits(1L, List.of(1L, 1L));
        TeacherResponse result = service.setTeacherUnits(1L, List.of(1L));

        assertEquals(List.of(u1), t.getCurricularUnits());
        assertEquals(List.of(1L), unitIdsOf(result));
    }

    @Test
    @DisplayName("setTeacherUnits with an empty list removes every unit")
    void setUnitsEmptyListRemovesAll() {
        Teacher t = teacher(1L, "Rui", "rui@x.pt");
        t.getCurricularUnits().add(unit(1L, "U1"));
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(t));

        TeacherResponse result = service.setTeacherUnits(1L, List.of());

        assertTrue(t.getCurricularUnits().isEmpty());
        assertTrue(result.curricularUnits().isEmpty());
    }

    @Test
    @DisplayName("setTeacherUnits throws 404 when some unit does not exist and leaves the teacher untouched")
    void setUnitsUnknownUnit() {
        Teacher t = teacher(1L, "Rui", "rui@x.pt");
        CurricularUnit u1 = unit(1L, "U1");
        t.getCurricularUnits().add(u1);
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(t));
        when(unitRepository.findAllById(Set.of(2L, 3L))).thenReturn(List.of(unit(2L, "U2"))); // 3 was not found

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.setTeacherUnits(1L, List.of(2L, 3L)));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        assertEquals(List.of(u1), t.getCurricularUnits());
    }

    @Test
    @DisplayName("setTeacherUnits throws 404 when the teacher does not exist")
    void setUnitsTeacherNotFound() {
        when(teacherRepository.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.setTeacherUnits(99L, List.of(1L)));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verifyNoInteractions(unitRepository);
    }

    @Test
    @DisplayName("setTeacherUnits throws 400 when the list has a null id")
    void setUnitsNullId() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.setTeacherUnits(1L, Arrays.asList(1L, null)));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(teacherRepository, unitRepository);
    }

    @Test
    @DisplayName("createTeacher refuses an e-mail already used by an administrator or a student (409)")
    void createWithEmailOfAnotherAccountType() {
        // rui@x.pt belongs to an administrator: login would always enter as the admin
        when(adminRepository.findByEmailAdmin("rui@x.pt")).thenReturn(new Admin(1L, "Rui", "rui@x.pt", "hash"));
        ResponseStatusException byAdmin = assertThrows(ResponseStatusException.class,
                () -> service.createTeacher(request("Rui", "rui@x.pt")));
        // 409 saying which kind of account already has the e-mail
        assertEquals(HttpStatus.CONFLICT, byAdmin.getStatusCode());
        assertEquals("Já existe um administrador com o email rui@x.pt", byAdmin.getReason());

        // ana@x.pt belongs to a student
        when(studentRepository.findByEmailStudent("ana@x.pt")).thenReturn(new Student(7L, "2024007", "Ana", "ana@x.pt", 2024));
        ResponseStatusException byStudent = assertThrows(ResponseStatusException.class,
                () -> service.createTeacher(request("Ana", "ana@x.pt")));
        assertEquals("Já existe um estudante com o email ana@x.pt", byStudent.getReason());

        // In neither case is the teacher saved
        verify(teacherRepository, never()).save(any());
    }

    @Test
    @DisplayName("setActive(false) deactivates the teacher and removes all their units")
    void deactivate() {
        // Teacher 1 is active and teaches ESOF and BD
        Teacher rui = new Teacher(1L, "Rui Silva", "rui@studymatch.pt");
        rui.getCurricularUnits().addAll(List.of(unit(10L, "ESOF"), unit(11L, "BD")));
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(rui));

        TeacherResponse response = service.setActive(1L, false);

        // The entity and the response say inactive; name and e-mail are not touched
        assertFalse(rui.isActive());
        assertFalse(response.active());
        assertEquals("Rui Silva", response.nameTeacher());
        assertEquals("rui@studymatch.pt", response.emailTeacher());
        // The teacher no longer teaches any unit: the admin must associate them with another teacher
        assertTrue(rui.getCurricularUnits().isEmpty());
        assertTrue(response.curricularUnits().isEmpty());
    }

    @Test
    @DisplayName("setActive(true) activates the teacher again, but without the units they had")
    void activate() {
        // Rui taught ESOF and was then deactivated, which removed the unit
        Teacher rui = new Teacher(1L, "Rui Silva", "rui@studymatch.pt");
        rui.getCurricularUnits().add(unit(10L, "ESOF"));
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(rui));
        service.setActive(1L, false);

        TeacherResponse response = service.setActive(1L, true);

        // Active again, so they can log in again...
        assertTrue(rui.isActive());
        assertTrue(response.active());
        // ...but ESOF does not come back: the units must be given again in "Editar"
        assertTrue(rui.getCurricularUnits().isEmpty());
        assertTrue(response.curricularUnits().isEmpty());
    }

    @Test
    @DisplayName("updateTeacher refuses an inactive teacher with 409 and changes nothing")
    void updateInactiveTeacher() {
        // Rui is inactive; the request tries to change his name, e-mail and units
        Teacher rui = new Teacher(1L, "Rui", "rui@x.pt");
        rui.setActive(false);
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(rui));
        TeacherRequest change = new TeacherRequest("Rui Silva", "novo@x.pt", List.of(10L), PASSWORD);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.updateTeacher(1L, change));

        // 409 with a message that says what to do
        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        assertEquals("Não é possível editar um docente inativo. Ative-o primeiro.", e.getReason());
        // Nothing changed: same name, e-mail, password and still no units
        assertEquals("Rui", rui.getNameTeacher());
        assertEquals("rui@x.pt", rui.getEmailTeacher());
        assertNull(rui.getPasswordTeacher());
        assertTrue(rui.getCurricularUnits().isEmpty());
        // The units were not even looked up
        verifyNoInteractions(unitRepository);
    }

    @Test
    @DisplayName("setTeacherUnits refuses an inactive teacher with 409 and gives him no units")
    void setUnitsOfInactiveTeacher() {
        // Rui is inactive
        Teacher rui = new Teacher(1L, "Rui", "rui@x.pt");
        rui.setActive(false);
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(rui));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.setTeacherUnits(1L, List.of(10L)));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        // Still no units
        assertTrue(rui.getCurricularUnits().isEmpty());
        verifyNoInteractions(unitRepository);
    }

    @Test
    @DisplayName("Deactivating a teacher who is already inactive is not an error")
    void deactivateTwice() {
        // Teacher 1 is already inactive (e.g. the admin clicked twice)
        Teacher rui = new Teacher(1L, "Rui Silva", "rui@studymatch.pt");
        rui.setActive(false);
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(rui));

        // Nothing is thrown and the teacher stays inactive
        assertFalse(service.setActive(1L, false).active());
    }

    @Test
    @DisplayName("setActive returns 404 for a teacher that does not exist")
    void setActiveUnknownTeacher() {
        // There is no teacher 99
        when(teacherRepository.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.setActive(99L, false));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    @DisplayName("isDeactivated is true only for an existing teacher who was deactivated")
    void isDeactivated() {
        // Teacher 1 is active, teacher 2 inactive, teacher 3 does not exist
        Teacher active = new Teacher(1L, "Rui Silva", "rui@studymatch.pt");
        Teacher inactive = new Teacher(2L, "Ana Costa", "ana@studymatch.pt");
        inactive.setActive(false);
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(active));
        when(teacherRepository.findById(2L)).thenReturn(Optional.of(inactive));
        when(teacherRepository.findById(3L)).thenReturn(Optional.empty());

        assertFalse(service.isDeactivated(1L));
        assertTrue(service.isDeactivated(2L));
        // A missing teacher is not "deactivated" (teachers cannot be deleted, so this only happens in tests)
        assertFalse(service.isDeactivated(3L));
    }
}
