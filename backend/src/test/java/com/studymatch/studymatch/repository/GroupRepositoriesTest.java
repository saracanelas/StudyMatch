package com.studymatch.studymatch.repository;

import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Group;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.RolePreference;
import com.studymatch.studymatch.model.UnitEnrollment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class GroupRepositoriesTest {

    @Autowired private CurricularUnitRepository unitRepository;
    @Autowired private GroupAssignmentRepository assignmentRepository;
    @Autowired private GroupConfigurationRepository configurationRepository;
    @Autowired private RolePreferenceRepository preferenceRepository;
    @Autowired private UnitEnrollmentRepository enrollmentRepository;
    @Autowired private GroupRepository groupRepository;
    @Autowired private StudentGroupRepository studentGroupRepository;
    @Autowired private TestEntityManager em;

    private static final String YEAR = "2026/27";

    private CurricularUnit unit;
    private GroupAssignment assignment;
    private GroupConfiguration configuration;

    @BeforeEach
    void setUp() {
        unit = unitRepository.save(new CurricularUnit(null, "SQ", "Software Quality"));
        assignment = assignmentRepository.save(new GroupAssignment(unit, YEAR, "Projeto 1", null));
        configuration = configurationRepository.save(new GroupConfiguration(assignment, 2, List.of("A", "B")));
        preferenceRepository.save(new RolePreference(configuration, "111", List.of("A", "B")));
        preferenceRepository.save(new RolePreference(configuration, "222", List.of("B", "A")));
        em.flush();
    }

    @Test
    @DisplayName("findByGroupConfigurationIdConfiguration returns every answer of the configuration")
    void findAllAnswers() {
        // setUp saved the answers of students "111" and "222"; sorted because the order is not guaranteed
        List<String> students = preferenceRepository.findByGroupConfigurationIdConfiguration(
                configuration.getIdConfiguration()).stream().map(RolePreference::getStudentNumber).sorted().toList();

        assertEquals(List.of("111", "222"), students);
        // A configuration that does not exist has no answers
        assertTrue(preferenceRepository.findByGroupConfigurationIdConfiguration(-1L).isEmpty());
    }

    @Test
    @DisplayName("deleteByGroupConfigurationIdConfiguration removes every answer, so the configuration can be deleted")
    void deleteAllAnswersThenConfiguration() {
        preferenceRepository.deleteByGroupConfigurationIdConfiguration(configuration.getIdConfiguration());
        configurationRepository.delete(configuration);
        em.flush();

        assertEquals(0, preferenceRepository.count());
        assertFalse(configurationRepository.existsByAssignmentIdAssignment(assignment.getIdAssignment()));
    }

    @Test
    @DisplayName("enrollments are counted per unit and year, and a student cannot be enrolled twice in the same year")
    void enrollments() {
        // "111" and "222" this year
        enrollmentRepository.save(new UnitEnrollment(unit, "111", YEAR));
        enrollmentRepository.save(new UnitEnrollment(unit, "222", YEAR));
        em.flush();

        assertEquals(2, enrollmentRepository.countByCurricularUnitIdUnitAndAcademicYearAndActiveTrue(unit.getIdUnit(), YEAR));
        assertTrue(enrollmentRepository.existsByCurricularUnitIdUnitAndStudentNumberAndAcademicYearAndActiveTrue(
                unit.getIdUnit(), "111", YEAR));
        // "111" again in the same year is refused by the database
        assertThrows(DataIntegrityViolationException.class,
                () -> enrollmentRepository.saveAndFlush(new UnitEnrollment(unit, "111", YEAR)));
    }

    @Test
    @DisplayName("the same student can be enrolled in the unit again in another academic year (issue #115)")
    void enrollmentsInTwoYears() {
        // "111" took the unit last year and takes it again this year
        enrollmentRepository.save(new UnitEnrollment(unit, "111", "2025/26"));
        enrollmentRepository.saveAndFlush(new UnitEnrollment(unit, "111", YEAR));

        // Each year counts only its own enrollment
        assertEquals(1, enrollmentRepository.countByCurricularUnitIdUnitAndAcademicYearAndActiveTrue(unit.getIdUnit(), YEAR));
        assertEquals(1, enrollmentRepository.countByCurricularUnitIdUnitAndAcademicYearAndActiveTrue(unit.getIdUnit(), "2025/26"));
        // A year without enrollments has none
        assertFalse(enrollmentRepository.existsByCurricularUnitIdUnitAndStudentNumberAndAcademicYearAndActiveTrue(
                unit.getIdUnit(), "111", "2024/25"));
    }

    @Test
    @DisplayName("an inactive enrollment is only found by the queries that ask for it (issue #83)")
    void inactiveEnrollments() {
        // "111" is active in the unit and "222" was removed from it
        enrollmentRepository.save(new UnitEnrollment(unit, "111", YEAR));
        UnitEnrollment removed = new UnitEnrollment(unit, "222", YEAR);
        removed.setActive(false);
        enrollmentRepository.save(removed);
        em.flush();
        em.clear();

        Long idUnit = unit.getIdUnit();
        // The queries for the platform only see "111"
        assertEquals(1, enrollmentRepository.countByCurricularUnitIdUnitAndAcademicYearAndActiveTrue(idUnit, YEAR));
        assertFalse(enrollmentRepository.existsByCurricularUnitIdUnitAndStudentNumberAndAcademicYearAndActiveTrue(
                idUnit, "222", YEAR));
        assertTrue(enrollmentRepository.findByStudentNumberAndAcademicYearAndActiveTrue("222", YEAR).isEmpty());
        assertEquals(List.of("111"), enrollmentRepository
                .findByCurricularUnitIdUnitAndAcademicYearAndActiveOrderByStudentNumber(idUnit, YEAR, true)
                .stream().map(UnitEnrollment::getStudentNumber).toList());
        // The administrator's list of removed students only has "222"
        assertEquals(List.of("222"), enrollmentRepository
                .findByCurricularUnitIdUnitAndAcademicYearAndActiveOrderByStudentNumber(idUnit, YEAR, false)
                .stream().map(UnitEnrollment::getStudentNumber).toList());
        // Still found by the query used to remove and reactivate
        assertFalse(enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumberAndAcademicYear(idUnit, "222", YEAR)
                .orElseThrow().isActive());
    }

    // ----- Saved groups (issue #55) -----

    /**
     * Saves group {@code number} of the assignment with the given members (student number, role); a null role is a
     * student left over.
     */
    private Group saveGroup(int number, String... numbersAndRoles) {
        return saveGroup(assignment, number, numbersAndRoles);
    }

    /** Saves group {@code number} of the given assignment with the given members (student number, role). */
    private Group saveGroup(GroupAssignment groupAssignment, int number, String... numbersAndRoles) {
        Group group = new Group(groupAssignment, number, 14.0);
        for (int i = 0; i < numbersAndRoles.length; i += 2) {
            group.addMember(numbersAndRoles[i], 14.0, numbersAndRoles[i + 1],
                    numbersAndRoles[i + 1] == null ? null : 1);
        }
        return groupRepository.save(group);
    }

    @Test
    @DisplayName("a saved group keeps its members in order, with a null role for a student left over")
    void saveGroupWithMembers() {
        saveGroup(2, "333", "A", "444", "B");
        saveGroup(1, "111", "A", "222", "B", "555", null);
        em.flush();
        em.clear();

        List<Group> groups = groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(assignment.getIdAssignment());

        assertEquals(List.of(1, 2), groups.stream().map(Group::getGroupNumber).toList());
        assertEquals(List.of("111", "222", "555"),
                groups.get(0).getMembers().stream().map(m -> m.getStudentNumber()).toList());
        assertNull(groups.get(0).getMembers().get(2).getRole());
        assertTrue(groups.get(0).getMembers().stream().allMatch(m -> m.isActive()));
        assertTrue(groupRepository.existsByAssignmentIdAssignment(assignment.getIdAssignment()));
        assertEquals(2, groupRepository.countByAssignmentIdAssignment(assignment.getIdAssignment()));
    }

    @Test
    @DisplayName("findByGroupAssignmentIdAssignmentAndStudentNumber finds the group of a student in the assignment")
    void findGroupOfStudent() {
        saveGroup(1, "111", "A", "222", "B");
        saveGroup(2, "333", "A", "444", "B");
        em.flush();

        Long idAssignment = assignment.getIdAssignment();
        assertEquals(2, studentGroupRepository.findByGroupAssignmentIdAssignmentAndStudentNumber(idAssignment, "444")
                .orElseThrow().getGroup().getGroupNumber());
        assertTrue(studentGroupRepository.findByGroupAssignmentIdAssignmentAndStudentNumber(idAssignment, "999").isEmpty());
    }

    @Test
    @DisplayName("two assignments of the unit in the same year have their own groups, both found for the student")
    void groupsOfTwoAssignments() {
        // "Projeto 2" this year and "Projeto 1" last year, besides the "Projeto 1" of setUp
        GroupAssignment projeto2 = assignmentRepository.save(new GroupAssignment(unit, YEAR, "Projeto 2", null));
        GroupAssignment lastYear = assignmentRepository.save(new GroupAssignment(unit, "2025/26", "Projeto 1", null));
        // "111" is in group 1 of "Projeto 1", in group 3 of "Projeto 2" and in a group last year
        saveGroup(1, "111", "A", "222", "B");
        saveGroup(projeto2, 1, "333", "A", "444", "B");
        saveGroup(projeto2, 3, "111", "A", "555", "B");
        saveGroup(lastYear, 1, "111", "A");
        em.flush();

        // Group number 1 exists in both assignments: numbers are only unique inside an assignment
        assertEquals(2, groupRepository.countByAssignmentIdAssignment(projeto2.getIdAssignment()));
        // In each assignment the student has their own group
        assertEquals(3, studentGroupRepository.findByGroupAssignmentIdAssignmentAndStudentNumber(
                projeto2.getIdAssignment(), "111").orElseThrow().getGroup().getGroupNumber());
        // The places of "111" this year are the two of this year, not the one of last year
        assertEquals(2, studentGroupRepository
                .findByGroupAssignmentCurricularUnitIdUnitAndGroupAssignmentAcademicYearAndStudentNumber(
                        unit.getIdUnit(), YEAR, "111").size());
    }

    @Test
    @DisplayName("deleting the groups also deletes their members")
    void deleteGroupsWithMembers() {
        saveGroup(1, "111", "A", "222", "B");
        em.flush();

        groupRepository.deleteAll(groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(assignment.getIdAssignment()));
        em.flush();

        assertEquals(0, groupRepository.count());
        assertEquals(0, studentGroupRepository.count());
    }

    @Test
    @DisplayName("an assignment cannot have two groups with the same number")
    void uniqueGroupNumber() {
        saveGroup(1, "111", "A");

        // The ids are generated by the database, so the second group is inserted (and refused) straight away
        assertThrows(DataIntegrityViolationException.class, () -> saveGroup(1, "222", "A"));
    }

    @Test
    @DisplayName("a unit cannot have two assignments with the same name in the same year, but can in another year")
    void uniqueAssignmentName() {
        // "Projeto 1" of this year was saved in setUp; the same name next year is accepted
        assignmentRepository.saveAndFlush(new GroupAssignment(unit, "2027/28", "Projeto 1", null));

        // The check used before saving ignores the case of the name
        assertTrue(assignmentRepository.existsByCurricularUnitIdUnitAndAcademicYearAndNameIgnoreCase(
                unit.getIdUnit(), YEAR, "PROJETO 1"));
        // The database refuses the same name in the same year
        assertThrows(DataIntegrityViolationException.class, () -> assignmentRepository.saveAndFlush(
                new GroupAssignment(unit, YEAR, "Projeto 1", null)));
    }

    @Test
    @DisplayName("an assignment can only have one configuration")
    void oneConfigurationPerAssignment() {
        // setUp already gave "Projeto 1" a configuration
        assertThrows(DataIntegrityViolationException.class, () -> configurationRepository.saveAndFlush(
                new GroupConfiguration(assignment, 3, List.of("A", "B", "C"))));
    }

    @Test
    @DisplayName("the assignments of a unit are listed newest year first and, in each year, oldest first")
    void assignmentOrder() {
        // Saved out of order: last year, then this year's second assignment
        assignmentRepository.save(new GroupAssignment(unit, "2025/26", "Antigo", null));
        assignmentRepository.save(new GroupAssignment(unit, YEAR, "Projeto 2", null));
        em.flush();

        List<String> names = assignmentRepository
                .findByCurricularUnitIdUnitOrderByAcademicYearDescCreatedAtAscIdAssignmentAsc(unit.getIdUnit()).stream()
                .map(GroupAssignment::getName).toList();
        assertEquals(List.of("Projeto 1", "Projeto 2", "Antigo"), names);
    }
}
