package com.studymatch.studymatch.repository;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Teacher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class TeacherRepositoryTest {

    @Autowired private CurricularUnitRepository unitRepository;
    @Autowired private TeacherRepository teacherRepository;
    @Autowired private TestEntityManager em;

    private Teacher teacher(String name, String email) {
        return new Teacher(null, name, email);
    }

    @Test
    @DisplayName("A teacher and all its fields are persisted and loaded back")
    void teacherPersists() {
        Long id = teacherRepository.save(teacher("Rui Silva", "rui@studymatch.pt")).getIdTeacher();
        em.flush();
        em.clear();

        Teacher loaded = teacherRepository.findById(id).orElseThrow();
        assertEquals("Rui Silva", loaded.getNameTeacher());
        assertEquals("rui@studymatch.pt", loaded.getEmailTeacher());
    }

    @Test
    @DisplayName("findByEmailTeacher finds an exact match and returns null otherwise")
    void findByEmail() {
        teacherRepository.save(teacher("Rui Silva", "rui@studymatch.pt"));

        assertNotNull(teacherRepository.findByEmailTeacher("rui@studymatch.pt"));
        assertNull(teacherRepository.findByEmailTeacher("other@studymatch.pt"));
    }

    @Test
    @DisplayName("Two teachers cannot share the same e-mail")
    void emailIsUnique() {
        teacherRepository.saveAndFlush(teacher("Rui Silva", "rui@studymatch.pt"));

        assertThrows(DataIntegrityViolationException.class,
                () -> teacherRepository.saveAndFlush(teacher("Rita Silva", "rui@studymatch.pt")));
    }

        @Test
    @DisplayName("The units of a teacher are persisted, loaded back, and shared units keep every teacher")
    void unitsPersist() {
        CurricularUnit sq = unitRepository.save(new CurricularUnit(null, "SQ", "Software Quality"));
        CurricularUnit bd = unitRepository.save(new CurricularUnit(null, "BD", "Databases"));
        Teacher rui = teacher("Rui Silva", "rui@studymatch.pt");
        rui.getCurricularUnits().add(sq);
        rui.getCurricularUnits().add(bd);
        Teacher rita = teacher("Rita Santos", "rita@studymatch.pt");
        rita.getCurricularUnits().add(sq);
        Long ruiId = teacherRepository.save(rui).getIdTeacher();
        Long ritaId = teacherRepository.save(rita).getIdTeacher();
        em.flush();
        em.clear();

        Teacher loadedRui = teacherRepository.findById(ruiId).orElseThrow();
        Teacher loadedRita = teacherRepository.findById(ritaId).orElseThrow();
        assertEquals(List.of("BD", "SQ"), loadedRui.getCurricularUnits().stream().map(CurricularUnit::getCodeUnit).sorted().toList());
        assertEquals(List.of("SQ"), loadedRita.getCurricularUnits().stream().map(CurricularUnit::getCodeUnit).toList());
    }

    @Test
    @DisplayName("Removing a unit from a teacher only removes the association, not the unit")
    void unitsCanBeRemoved() {
        CurricularUnit sq = unitRepository.save(new CurricularUnit(null, "SQ", "Software Quality"));
        Teacher rui = teacher("Rui Silva", "rui@studymatch.pt");
        rui.getCurricularUnits().add(sq);
        Long ruiId = teacherRepository.save(rui).getIdTeacher();
        em.flush();
        em.clear();

        Teacher loaded = teacherRepository.findById(ruiId).orElseThrow();
        loaded.getCurricularUnits().clear();
        em.flush();
        em.clear();

        assertTrue(teacherRepository.findById(ruiId).orElseThrow().getCurricularUnits().isEmpty());
        assertTrue(unitRepository.findById(sq.getIdUnit()).isPresent());
    }
}