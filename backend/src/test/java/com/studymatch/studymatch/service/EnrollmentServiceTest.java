package com.studymatch.studymatch.service;

import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Group;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.StudentGroup;
import com.studymatch.studymatch.model.UnitEnrollment;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.GroupAssignmentRepository;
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

/**
 * Unit tests of {@link EnrollmentService}, with the repositories mocked. The enrollments are per academic year
 * (issue #115): the administrator always works in the current one, {@link #YEAR}.
 */
class EnrollmentServiceTest {

    /** The current academic year, the one the administrator works in. */
    private static final String YEAR = AcademicYears.current();

    private UnitEnrollmentRepository enrollmentRepository;
    private CurricularUnitRepository unitRepository;
    private GroupAssignmentRepository assignmentRepository;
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
        assignmentRepository = Mockito.mock(GroupAssignmentRepository.class);
        configurationRepository = Mockito.mock(GroupConfigurationRepository.class);
        studentGroupRepository = Mockito.mock(StudentGroupRepository.class);
        notificationService = Mockito.mock(NotificationService.class);
        studentRepository = Mockito.mock(StudentRepository.class);
        service = new EnrollmentService(enrollmentRepository, unitRepository, assignmentRepository,
                configurationRepository, studentGroupRepository, notificationService, studentRepository);
        when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));
    }

    /** An enrollment of the student in the unit this year. */
    private UnitEnrollment active(String number) {
        return new UnitEnrollment(unit, number, YEAR);
    }

    /** An enrollment of the student in the unit this year that was removed, i.e. inactive. */
    private UnitEnrollment inactive(String number) {
        UnitEnrollment enrollment = active(number);
        enrollment.setActive(false);
        return enrollment;
    }

    /** Makes the repository find the given enrollment of the student this year. */
    private void givenEnrollment(String number, UnitEnrollment enrollment) {
        when(enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumberAndAcademicYear(1L, number, YEAR))
                .thenReturn(Optional.ofNullable(enrollment));
    }

    /** A saved place of the student in group 1 of an assignment of the unit this year, active or not. */
    private StudentGroup placeInGroup(String assignmentName, String number, boolean active) {
        Group group = new Group(new GroupAssignment(unit, YEAR, assignmentName, null), 1, 14.0);
        group.addMember(number, 14.0, "Leader", 1);
        StudentGroup place = group.getMembers().get(0);
        place.setActive(active);
        return place;
    }

    /** Makes the repository find the given places of the student in this year's groups of the unit. */
    private void givenPlaces(String number, StudentGroup... places) {
        when(studentGroupRepository.findByGroupAssignmentCurricularUnitIdUnitAndGroupAssignmentAcademicYearAndStudentNumber(
                1L, YEAR, number)).thenReturn(List.of(places));
    }

    @Test
    @DisplayName("getStudents returns the active student numbers of the unit this year")
    void getStudents() {
        when(enrollmentRepository.findByCurricularUnitIdUnitAndAcademicYearAndActiveOrderByStudentNumber(1L, YEAR, true))
                .thenReturn(List.of(active("111"), active("222")));

        assertEquals(List.of("111", "222"), service.getStudents(1L));
    }

    @Test
    @DisplayName("getStudents with an academic year returns the students of that year only")
    void getStudentsOfAYear() {
        // Last year SQ had "777"; this year it has "111"
        when(enrollmentRepository.findByCurricularUnitIdUnitAndAcademicYearAndActiveOrderByStudentNumber(1L, "2025/26", true))
                .thenReturn(List.of(new UnitEnrollment(unit, "777", "2025/26")));
        when(enrollmentRepository.findByCurricularUnitIdUnitAndAcademicYearAndActiveOrderByStudentNumber(1L, YEAR, true))
                .thenReturn(List.of(active("111")));

        // Each year gives its own students (used to form the groups of an assignment of that year)
        assertEquals(List.of("777"), service.getStudents(1L, "2025/26"));
        assertEquals(List.of("111"), service.getStudents(1L, YEAR));
    }

    @Test
    @DisplayName("getInactiveStudents returns the students removed from the unit, or 404 for a unit that does not exist")
    void getInactiveStudents() {
        // Student "333" was removed from unit 1, so the repository returns them only when asked for inactive ones
        when(enrollmentRepository.findByCurricularUnitIdUnitAndAcademicYearAndActiveOrderByStudentNumber(1L, YEAR, false))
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
    @DisplayName("enrollStudent saves the trimmed number in the current year and does not notify without assignments")
    void enrollWithoutAssignments() {
        assertEquals("12345", service.enrollStudent(1L, " 12345 "));

        // Saved with the current academic year
        verify(enrollmentRepository).save(argThat(e -> e.getStudentNumber().equals("12345")
                && e.getAcademicYear().equals(YEAR)));
        verifyNoInteractions(notificationService);
    }

    @Test
    @DisplayName("enrollStudent notifies the student of each open, configured assignment of the unit this year")
    void enrollWithOpenAssignments() {
        // This year SQ has: "Projeto 1" by roles, "Projeto 2" in cold start, "Projeto 3" without configuration
        // and "Projeto 4" whose groups are already formed
        GroupAssignment roles = new GroupAssignment(unit, YEAR, "Projeto 1", null);
        GroupAssignment coldStart = new GroupAssignment(unit, YEAR, "Projeto 2", null);
        GroupAssignment notConfigured = new GroupAssignment(unit, YEAR, "Projeto 3", null);
        GroupAssignment formed = new GroupAssignment(unit, YEAR, "Projeto 4", null);
        formed.setStatus(AssignmentStatus.GROUPS_FORMED);
        when(assignmentRepository.findByCurricularUnitIdUnitAndAcademicYearOrderByCreatedAtAscIdAssignmentAsc(1L, YEAR))
                .thenReturn(List.of(roles, coldStart, notConfigured, formed));
        when(configurationRepository.findByAssignmentIdAssignment(any())).thenReturn(Optional.empty());
        // The assignments have no id outside the database, so the configurations are found in order
        when(configurationRepository.findByAssignmentIdAssignment(null))
                .thenReturn(Optional.of(new GroupConfiguration(roles, 2, List.of("A", "B"))))
                .thenReturn(Optional.of(GroupConfiguration.coldStart(coldStart, 2)))
                .thenReturn(Optional.empty());

        service.enrollStudent(1L, "12345");

        // One notification for each configured open assignment, with the words of its mode
        verify(notificationService).notifyConfigurationOpened(roles, List.of("12345"));
        verify(notificationService).notifyColdStartOpened(coldStart, List.of("12345"));
        // Nothing about the assignment without configuration, nor about the one whose groups are formed
        verify(notificationService, never()).notifyConfigurationOpened(eq(notConfigured), any());
        verify(notificationService, never()).notifyConfigurationOpened(eq(formed), any());
        verify(notificationService, never()).notifyColdStartOpened(eq(formed), any());
    }

    @Test
    @DisplayName("enrollStudent returns 409 when the student is already in the unit this year")
    void enrollTwice() {
        givenEnrollment("12345", active("12345"));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.enrollStudent(1L, "12345"));
        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        assertTrue(e.getReason().contains("já está associado"));
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    @DisplayName("enrollStudent accepts a student who took the unit in another year")
    void enrollAgainInAnotherYear() {
        // "12345" was in SQ last year; there is no enrollment this year
        when(enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumberAndAcademicYear(1L, "12345", "2025/26"))
                .thenReturn(Optional.of(new UnitEnrollment(unit, "12345", "2025/26")));

        // Enrolled again, this time in the current year
        assertEquals("12345", service.enrollStudent(1L, "12345"));
        verify(enrollmentRepository).save(argThat(e -> e.getAcademicYear().equals(YEAR)));
    }

    @Test
    @DisplayName("enrollStudent returns 409 for a removed student, who must be reactivated instead")
    void enrollRemovedStudent() {
        // Student "12345" was removed from the unit this year: their enrollment still exists, inactive
        givenEnrollment("12345", inactive("12345"));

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
    @DisplayName("removeStudent makes the enrollment and every place in this year's groups inactive, deleting nothing")
    void removeStudent() {
        // Student "12345" is active in the unit and is in the groups of two assignments of this year
        UnitEnrollment enrollment = active("12345");
        givenEnrollment("12345", enrollment);
        StudentGroup projeto1 = placeInGroup("Projeto 1", "12345", true);
        StudentGroup projeto2 = placeInGroup("Projeto 2", "12345", true);
        givenPlaces("12345", projeto1, projeto2);

        service.removeStudent(1L, "12345");

        // The enrollment and both places become inactive, and the enrollment is kept instead of deleted
        assertFalse(enrollment.isActive());
        assertFalse(projeto1.isActive());
        assertFalse(projeto2.isActive());
        verify(enrollmentRepository, never()).delete(any());
    }

    @Test
    @DisplayName("removeStudent also works when the groups were not saved yet")
    void removeStudentWithoutGroups() {
        // Student "12345" is active in the unit, but no groups were saved, so they have no place in one
        UnitEnrollment enrollment = active("12345");
        givenEnrollment("12345", enrollment);
        givenPlaces("12345");

        service.removeStudent(1L, "12345");

        // Only the enrollment becomes inactive, without failing for the missing place
        assertFalse(enrollment.isActive());
    }

    @Test
    @DisplayName("removeStudent returns 404 for a student who was already removed")
    void removeTwice() {
        // Student "12345" was already removed: their enrollment is inactive
        givenEnrollment("12345", inactive("12345"));

        // Removing them again is refused as if they were not in the unit
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.removeStudent(1L, "12345"));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    @DisplayName("reactivateStudent makes the enrollment and the places in this year's groups active again")
    void reactivateStudent() {
        // Student "12345" was removed after the groups were saved: enrollment and place are both inactive
        UnitEnrollment enrollment = inactive("12345");
        givenEnrollment("12345", enrollment);
        StudentGroup place = placeInGroup("Projeto 1", "12345", false);
        givenPlaces("12345", place);

        // The number is accepted with spaces around it, like in the other operations, and returned trimmed
        assertEquals("12345", service.reactivateStudent(1L, " 12345 "));

        // Both are active again, so the student is back in the same group
        assertTrue(enrollment.isActive());
        assertTrue(place.isActive());
    }

    @Test
    @DisplayName("reactivateStudent returns 409 for an active student and 404 for one never associated with the unit")
    void reactivateErrors() {
        // "111" is still active in the unit; "999" was never associated with it this year
        givenEnrollment("111", active("111"));
        givenEnrollment("999", null);

        // There is nothing to reactivate in either case
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class, () -> service.reactivateStudent(1L, "111")).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.reactivateStudent(1L, "999")).getStatusCode());
    }

    @Test
    @DisplayName("isEnrolled and countStudents only count active enrollments of the given year")
    void activeOnly() {
        // The service must use the queries that ask for active enrollments of the year only
        when(enrollmentRepository.existsByCurricularUnitIdUnitAndStudentNumberAndAcademicYearAndActiveTrue(1L, "111", YEAR))
                .thenReturn(true);
        when(enrollmentRepository.countByCurricularUnitIdUnitAndAcademicYearAndActiveTrue(1L, YEAR)).thenReturn(3L);

        // Without a year, isEnrolled uses the current one
        assertTrue(service.isEnrolled(1L, "111"));
        assertTrue(service.isEnrolled(1L, "111", YEAR));
        // Another year has its own enrollments (none here)
        assertFalse(service.isEnrolled(1L, "111", "2025/26"));
        assertEquals(3, service.countStudents(1L, YEAR));
    }

    @Test
    @DisplayName("removeStudent returns 404 when the student is not in the unit")
    void removeUnknownStudent() {
        givenEnrollment("12345", null);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.removeStudent(1L, "12345"));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    @DisplayName("getUnitsOf returns the units the student is actively enrolled in, in the given year")
    void unitsOfStudent() {
        // "12345" takes SQ and BD this year
        CurricularUnit bd = new CurricularUnit(2L, "BD", "Bases de Dados");
        when(enrollmentRepository.findByStudentNumberAndAcademicYearAndActiveTrue("12345", YEAR))
                .thenReturn(List.of(active("12345"), new UnitEnrollment(bd, "12345", YEAR)));

        assertEquals(List.of(unit, bd), service.getUnitsOf("12345", YEAR));
        // An invalid number is refused before reading anything
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class, () -> service.getUnitsOf("12 34", YEAR)).getStatusCode());
    }

    @Test
    @DisplayName("removeStudentFromAllUnits removes the student from every unit this year and from the saved groups")
    void removeFromAllUnits() {
        // This year the student is associated with SQ (with a place in a saved group) and with AL
        CurricularUnit al = new CurricularUnit(2L, "AL", "Algebra");
        UnitEnrollment inSq = active("12345");
        UnitEnrollment inAl = new UnitEnrollment(al, "12345", YEAR);
        when(enrollmentRepository.findByStudentNumberAndAcademicYearAndActiveTrue("12345", YEAR))
                .thenReturn(List.of(inSq, inAl));
        StudentGroup place = placeInGroup("Projeto 1", "12345", true);
        givenPlaces("12345", place);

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
        // Student 12345 exists and was deactivated; they had been removed from SQ this year
        Student student = new Student(1L, "12345", "Ana", "ana@x.pt", 2024);
        student.setActive(false);
        when(studentRepository.findByNumberStudent("12345")).thenReturn(student);
        UnitEnrollment old = inactive("12345");
        givenEnrollment("12345", old);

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
