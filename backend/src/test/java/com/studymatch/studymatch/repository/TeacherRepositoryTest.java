package com.studymatch.studymatch.repository;

import com.studymatch.studymatch.model.Teacher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class TeacherRepositoryTest {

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
}