package com.studymatch.studymatch.repository;

import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Group;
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
    @Autowired private GroupConfigurationRepository configurationRepository;
    @Autowired private RolePreferenceRepository preferenceRepository;
    @Autowired private UnitEnrollmentRepository enrollmentRepository;
    @Autowired private GroupRepository groupRepository;
    @Autowired private StudentGroupRepository studentGroupRepository;
    @Autowired private TestEntityManager em;

    private CurricularUnit unit;
    private GroupConfiguration configuration;

    @BeforeEach
    void setUp() {
        unit = unitRepository.save(new CurricularUnit(null, "SQ", "Software Quality"));
        configuration = configurationRepository.save(new GroupConfiguration(unit, 2, List.of("A", "B")));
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
        assertFalse(configurationRepository.existsByCurricularUnitIdUnit(unit.getIdUnit()));
    }

    @Test
    @DisplayName("enrollments are counted per unit and a student cannot be enrolled twice")
    void enrollments() {
        enrollmentRepository.save(new UnitEnrollment(unit, "111"));
        enrollmentRepository.save(new UnitEnrollment(unit, "222"));
        em.flush();

        assertEquals(2, enrollmentRepository.countByCurricularUnitIdUnitAndActiveTrue(unit.getIdUnit()));
        assertTrue(enrollmentRepository.existsByCurricularUnitIdUnitAndStudentNumberAndActiveTrue(unit.getIdUnit(), "111"));
        assertThrows(DataIntegrityViolationException.class,
                () -> enrollmentRepository.saveAndFlush(new UnitEnrollment(unit, "111")));
    }

    @Test
    @DisplayName("an inactive enrollment is only found by the queries that ask for it (issue #83)")
    void inactiveEnrollments() {
        // "111" is active in the unit and "222" was removed from it
        enrollmentRepository.save(new UnitEnrollment(unit, "111"));
        UnitEnrollment removed = new UnitEnrollment(unit, "222");
        removed.setActive(false);
        enrollmentRepository.save(removed);
        em.flush();
        em.clear();

        Long idUnit = unit.getIdUnit();
        // The queries for the platform only see "111"
        assertEquals(1, enrollmentRepository.countByCurricularUnitIdUnitAndActiveTrue(idUnit));
        assertFalse(enrollmentRepository.existsByCurricularUnitIdUnitAndStudentNumberAndActiveTrue(idUnit, "222"));
        assertTrue(enrollmentRepository.findByStudentNumberAndActiveTrue("222").isEmpty());
        assertEquals(List.of("111"), enrollmentRepository.findByCurricularUnitIdUnitAndActiveOrderByStudentNumber(idUnit, true)
                .stream().map(UnitEnrollment::getStudentNumber).toList());
        // The administrator's list of removed students only has "222"
        assertEquals(List.of("222"), enrollmentRepository.findByCurricularUnitIdUnitAndActiveOrderByStudentNumber(idUnit, false)
                .stream().map(UnitEnrollment::getStudentNumber).toList());
        // Still found by the query used to remove and reactivate
        assertFalse(enrollmentRepository.findByCurricularUnitIdUnitAndStudentNumber(idUnit, "222").orElseThrow().isActive());
    }

    // ----- Saved groups (issue #55) -----

    /**
     * Saves group {@code number} of the unit with the given members (student number, role); a null role is a
     * student left over.
     */
    private Group saveGroup(int number, String... numbersAndRoles) {
        Group group = new Group(unit, number, 14.0);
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

        List<Group> groups = groupRepository.findByCurricularUnitIdUnitOrderByGroupNumber(unit.getIdUnit());

        assertEquals(List.of(1, 2), groups.stream().map(Group::getGroupNumber).toList());
        assertEquals(List.of("111", "222", "555"),
                groups.get(0).getMembers().stream().map(m -> m.getStudentNumber()).toList());
        assertNull(groups.get(0).getMembers().get(2).getRole());
        assertTrue(groups.get(0).getMembers().stream().allMatch(m -> m.isActive()));
        assertTrue(groupRepository.existsByCurricularUnitIdUnit(unit.getIdUnit()));
    }

    @Test
    @DisplayName("findByGroupCurricularUnitIdUnitAndStudentNumber finds the group of a student in the unit")
    void findGroupOfStudent() {
        saveGroup(1, "111", "A", "222", "B");
        saveGroup(2, "333", "A", "444", "B");
        em.flush();

        assertEquals(2, studentGroupRepository.findByGroupCurricularUnitIdUnitAndStudentNumber(unit.getIdUnit(), "444")
                .orElseThrow().getGroup().getGroupNumber());
        assertTrue(studentGroupRepository.findByGroupCurricularUnitIdUnitAndStudentNumber(unit.getIdUnit(), "999").isEmpty());
    }

    @Test
    @DisplayName("deleting the groups also deletes their members")
    void deleteGroupsWithMembers() {
        saveGroup(1, "111", "A", "222", "B");
        em.flush();

        groupRepository.deleteAll(groupRepository.findByCurricularUnitIdUnitOrderByGroupNumber(unit.getIdUnit()));
        em.flush();

        assertEquals(0, groupRepository.count());
        assertEquals(0, studentGroupRepository.count());
    }

    @Test
    @DisplayName("a unit cannot have two groups with the same number")
    void uniqueGroupNumber() {
        saveGroup(1, "111", "A");

        // The ids are generated by the database, so the second group is inserted (and refused) straight away
        assertThrows(DataIntegrityViolationException.class, () -> saveGroup(1, "222", "A"));
    }
}
