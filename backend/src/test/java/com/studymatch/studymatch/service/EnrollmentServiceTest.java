package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.CurricularUnitResponse;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Group;
import com.studymatch.studymatch.model.GroupFormationMode;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentGroup;
import com.studymatch.studymatch.model.UnitEnrollment;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.GroupConfigurationRepository;
import com.studymatch.studymatch.repository.StudentGroupRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.UnitEnrollmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EnrollmentServiceTest {

    private UnitEnrollmentRepository enrollmentRepository;
    private CurricularUnitRepository unitRepository;
    private GroupConfigurationRepository configurationRepository;
    private StudentGroupRepository studentGroupRepository;
    private NotificationService notificationService;
    private StudentRepository studentRepository;
    private EnrollmentService service;
    private final CurricularUnit unit = new CurricularUnit(1L, "SQ", "Software Quality");

    @BeforeEach
    void setUp() {
        enrollmentRepository = Mockito.mock(UnitEnrollmentRepository.class);
        unitRepository = Mockito.mock(CurricularUnitRepository.class);
        configurationRepository = Mockito.mock(GroupConfigurationRepository.class);
        studentGroupRepository = Mockito.mock(StudentGroupRepository.class);
        notificationService = Mockito.mock(NotificationService.class);
        studentRepository = Mockito.mock(StudentRepository.class);
        service = new EnrollmentService(enrollmentRepository, unitRepository, configurationRepository,
                studentGroupRepository, notificationService, studentRepository);
        when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));
    }

    /** An enrollment of the student in the unit that was removed, i.e. inactive. */
    private UnitEnrollment inactive(String number) {
        UnitEnrollment enrollment = new UnitEnrollment(unit, number);
        enrollment.setActive(false);
        return enrollment;
    }

    /** A saved place of the student in group 1 of the unit, active or not. */
    private StudentGroup placeInGroup(String number, boolean active) {
        Group group = new Group(unit, 1, 14.0);
        group.addMember(number, 14.0, "Leader", 1);
        StudentGroup place = group.getMembers().get(0);
        place.setActive(active);
        when(studentGroupRepository.findByGroupCurricularUnitIdUnitAndStudentNumber(1L, number))
                .thenReturn(Optional.of(place));
        return place;
    }

    @Test
    @DisplayName("getStudents returns the active student numbers of the unit")
    void getStudents() {
        when(enrollmentRepository.findByCurricularUnitIdUnitAndActiveOrderByStudentNumber(1L, true))
                .thenReturn(List.of(new UnitEnrollment(unit, "111"), new UnitEnrollment(unit, "222")));

        assertEquals(List.of("111", "222"), service.getStudents(1L));
    }

    @Test
    @DisplayName("getInactiveStudents returns the students removed from the unit, or 404 for a unit that does not exist")
    void getInactiveStudents() {
        // Student "333" was removed from unit 1, so the repository returns them only when asked for inactive ones
        when(enrollmentRepository.findByCurricularUnitIdUnitAndActiveOrderByStudentNumber(1L, false))
                .thenReturn(List.of(inactive("333")));

        // The administrator gets the removed student's number
        assertEquals(List.of("333"), service.getInactiveStudents(1L));
        // Unit 9 does not exist (setUp only knows unit 1), so the list cannot be asked for: 404
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.getInactiveStudents(9L)).getStatusCode());
    }

    @Test
    @DisplayName("getStudents returns 404 when the unit does not exist")
    void getStudentsUnitNotFound() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.getStudents(9L));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    @DisplayName("enrollStudent saves the trimmed number and does not notify while the unit is closed")
    void enrollWithoutConfiguration() {
        assertEquals("12345", service.enrollStudent(1L, " 12345 "));

        verify(enrollmentRepository).save(argThat(e -> e.getStudentNumber().equals("12345")));
        verifyNoInteractions(notificationService);
    }

    @Test
    @DisplayName("enrollStudent notifies the student when the unit already has a configuration")
    void enrollWithOpenConfiguration() {
        when(configurationRepository.existsByCurricularUnitIdUnit(1L)).thenReturn(true);

        service.enrollStudent(1L, "12345");

        verify(notificationService).notifyConfigurationOpened(unit, List.of("12345"));
    }

    @Test
    @DisplayName("enrollStudent returns 409 when the student is already in the unit")
    void enrollTwice() {
        when(enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumber(1L, "12345"))
                .thenReturn(Optional.of(new UnitEnrollment(unit, "12345")));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.enrollStudent(1L, "12345"));
        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        assertTrue(e.getReason().contains("já está associado"));
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    @DisplayName("enrollStudent returns 409 for a removed student, who must be reactivated instead")
    void enrollRemovedStudent() {
        // Student "12345" was removed from the unit before: their enrollment still exists, inactive
        when(enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumber(1L, "12345"))
                .thenReturn(Optional.of(inactive("12345")));

        // Associating them again is refused, with a message that tells the administrator to reactivate them,
        // and no second enrollment is created
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.enrollStudent(1L, "12345"));
        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        assertTrue(e.getReason().contains("reative"));
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    @DisplayName("enrollStudent returns 400 for an invalid student number")
    void enrollInvalidNumber() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.enrollStudent(1L, "12 34"));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    @DisplayName("removeStudent makes the enrollment and the place in the saved groups inactive, deleting nothing")
    void removeStudent() {
        // Student "12345" is active in the unit and has a place in the saved groups
        UnitEnrollment enrollment = new UnitEnrollment(unit, "12345");
        when(enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumber(1L, "12345"))
                .thenReturn(Optional.of(enrollment));
        StudentGroup place = placeInGroup("12345", true);

        service.removeStudent(1L, "12345");

        // Both become inactive, and the enrollment is kept instead of deleted
        assertFalse(enrollment.isActive());
        assertFalse(place.isActive());
        verify(enrollmentRepository, never()).delete(any());
    }

    @Test
    @DisplayName("removeStudent also works when the groups were not saved yet")
    void removeStudentWithoutGroups() {
        // Student "12345" is active in the unit, but the groups were not saved, so they have no place in one
        UnitEnrollment enrollment = new UnitEnrollment(unit, "12345");
        when(enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumber(1L, "12345"))
                .thenReturn(Optional.of(enrollment));
        when(studentGroupRepository.findByGroupCurricularUnitIdUnitAndStudentNumber(1L, "12345"))
                .thenReturn(Optional.empty());

        service.removeStudent(1L, "12345");

        // Only the enrollment becomes inactive, without failing for the missing place
        assertFalse(enrollment.isActive());
    }

    @Test
    @DisplayName("removeStudent returns 404 for a student who was already removed")
    void removeTwice() {
        // Student "12345" was already removed: their enrollment is inactive
        when(enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumber(1L, "12345"))
                .thenReturn(Optional.of(inactive("12345")));

        // Removing them again is refused as if they were not in the unit
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.removeStudent(1L, "12345"));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    @DisplayName("reactivateStudent makes the enrollment and the place in the saved groups active again")
    void reactivateStudent() {
        // Student "12345" was removed after the groups were saved: enrollment and place are both inactive
        UnitEnrollment enrollment = inactive("12345");
        when(enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumber(1L, "12345"))
                .thenReturn(Optional.of(enrollment));
        StudentGroup place = placeInGroup("12345", false);

        // The number is accepted with spaces around it, like in the other operations, and returned trimmed
        assertEquals("12345", service.reactivateStudent(1L, " 12345 "));

        // Both are active again, so the student is back in the same group
        assertTrue(enrollment.isActive());
        assertTrue(place.isActive());
    }

    @Test
    @DisplayName("reactivateStudent returns 409 for an active student and 404 for one never associated with the unit")
    void reactivateErrors() {
        // "111" is still active in the unit; "999" was never associated with it
        when(enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumber(1L, "111"))
                .thenReturn(Optional.of(new UnitEnrollment(unit, "111")));
        when(enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumber(1L, "999")).thenReturn(Optional.empty());

        // There is nothing to reactivate in either case
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class, () -> service.reactivateStudent(1L, "111")).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.reactivateStudent(1L, "999")).getStatusCode());
    }

    @Test
    @DisplayName("isEnrolled and countStudents only count active enrollments")
    void activeOnly() {
        // The service must use the queries that ask for active enrollments only: inactive ones are not counted
        when(enrollmentRepository.existsByCurricularUnitIdUnitAndStudentNumberAndActiveTrue(1L, "111")).thenReturn(true);
        when(enrollmentRepository.countByCurricularUnitIdUnitAndActiveTrue(1L)).thenReturn(3L);

        assertTrue(service.isEnrolled(1L, "111"));
        assertEquals(3, service.countStudents(1L));
    }

    @Test
    @DisplayName("removeStudent returns 404 when the student is not in the unit")
    void removeUnknownStudent() {
        when(enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumber(1L, "12345"))
                .thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.removeStudent(1L, "12345"));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    @DisplayName("getOpenUnits returns only the student's units with an open group configuration")
    void openUnitsOnly() {
        CurricularUnit closedUnit = new CurricularUnit(2L, "BD", "Bases de Dados");
        CurricularUnit otherOpenUnit = new CurricularUnit(3L, "AL", "Algoritmos");
        when(enrollmentRepository.findByStudentNumberAndActiveTrue("12345")).thenReturn(List.of(
                new UnitEnrollment(unit, "12345"),
                new UnitEnrollment(closedUnit, "12345"),
                new UnitEnrollment(otherOpenUnit, "12345")));
        when(configurationRepository.existsByCurricularUnitIdUnit(1L)).thenReturn(true);
        when(configurationRepository.existsByCurricularUnitIdUnit(2L)).thenReturn(false);
        when(configurationRepository.existsByCurricularUnitIdUnit(3L)).thenReturn(true);

        List<CurricularUnitResponse> openUnits = service.getOpenUnits("12345");

        assertEquals(List.of("AL", "SQ"), openUnits.stream().map(CurricularUnitResponse::codeUnit).toList());
    }

    @Test
    @DisplayName("getOpenUnits with ROLES leaves out the cold start units, which have no roles to rank")
    void openUnitsWithRolesOnly() {
        // The student is in SQ (configuration by roles) and AL (cold start configuration)
        CurricularUnit coldStartUnit = new CurricularUnit(3L, "AL", "Algoritmos");
        when(enrollmentRepository.findByStudentNumberAndActiveTrue("12345")).thenReturn(List.of(
                new UnitEnrollment(unit, "12345"),
                new UnitEnrollment(coldStartUnit, "12345")));
        when(configurationRepository.existsByCurricularUnitIdUnitAndMode(1L, GroupFormationMode.ROLES)).thenReturn(true);
        when(configurationRepository.existsByCurricularUnitIdUnitAndMode(3L, GroupFormationMode.ROLES)).thenReturn(false);
        when(configurationRepository.existsByCurricularUnitIdUnit(1L)).thenReturn(true);
        when(configurationRepository.existsByCurricularUnitIdUnit(3L)).thenReturn(true);

        // Role preferences page: only SQ, the cold start unit would only show "no roles to rank"
        assertEquals(List.of("SQ"), service.getOpenUnits("12345", GroupFormationMode.ROLES).stream()
                .map(CurricularUnitResponse::codeUnit).toList());
        // "My group" page (no mode): both, so the student still sees their cold start group
        assertEquals(List.of("AL", "SQ"), service.getOpenUnits("12345").stream()
                .map(CurricularUnitResponse::codeUnit).toList());
    }

    @Test
    @DisplayName("removeStudentFromAllUnits removes the student from every unit and from the saved groups")
    void removeFromAllUnits() {
        // The student is associated with SQ (with a place in a saved group) and with AL
        CurricularUnit al = new CurricularUnit(2L, "AL", "Algebra");
        UnitEnrollment inSq = new UnitEnrollment(unit, "12345");
        UnitEnrollment inAl = new UnitEnrollment(al, "12345");
        when(enrollmentRepository.findByStudentNumberAndActiveTrue("12345")).thenReturn(List.of(inSq, inAl));
        StudentGroup place = placeInGroup("12345", true);

        List<String> removedFrom = service.removeStudentFromAllUnits("12345");

        // Both enrollments and the group place become inactive (not deleted: the history stays)
        assertEquals(List.of("SQ", "AL"), removedFrom);
        assertFalse(inSq.isActive());
        assertFalse(inAl.isActive());
        assertFalse(place.isActive());
        verify(enrollmentRepository, never()).delete(any());
    }

    @Test
    @DisplayName("A deactivated student cannot be associated with a unit nor reactivated in it (409)")
    void deactivatedStudentIsRefused() {
        // Student 12345 exists and was deactivated; they had been removed from SQ before
        Student student = new Student(1L, "12345", "Ana", "ana@x.pt", 2024);
        student.setActive(false);
        when(studentRepository.findByNumberStudent("12345")).thenReturn(student);
        UnitEnrollment old = inactive("12345");
        when(enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumber(1L, "12345")).thenReturn(Optional.of(old));

        ResponseStatusException enroll = assertThrows(ResponseStatusException.class,
                () -> service.enrollStudent(1L, "12345"));
        ResponseStatusException reactivate = assertThrows(ResponseStatusException.class,
                () -> service.reactivateStudent(1L, "12345"));

        // 409 in both cases, with a message that says what to do, and nothing changes
        assertEquals(HttpStatus.CONFLICT, enroll.getStatusCode());
        assertEquals("O aluno 12345 está desativado. Ative-o primeiro.", enroll.getReason());
        assertEquals(HttpStatus.CONFLICT, reactivate.getStatusCode());
        assertFalse(old.isActive());
        verify(enrollmentRepository, never()).save(any());
    }
}
