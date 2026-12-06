package com.studymatch.studymatch.service;

import com.studymatch.studymatch.model.Admin;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.repository.AdminRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import com.studymatch.studymatch.service.AccountEmails.AccountType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests of {@link AccountEmails}: one e-mail can only belong to one account, whatever its kind (issue #107).
 */
class AccountEmailsTest {

    private AdminRepository adminRepository;
    private TeacherRepository teacherRepository;
    private StudentRepository studentRepository;
    private AccountEmails accountEmails;

    @BeforeEach
    void setUp() {
        adminRepository = Mockito.mock(AdminRepository.class);
        teacherRepository = Mockito.mock(TeacherRepository.class);
        studentRepository = Mockito.mock(StudentRepository.class);
        accountEmails = new AccountEmails(adminRepository, teacherRepository, studentRepository);
    }

    @Test
    @DisplayName("normalize removes the surrounding spaces and lower-cases the e-mail")
    void normalize() {
        // Typed with spaces and capitals, stored in one single form
        assertEquals("ana.costa@studymatch.pt", AccountEmails.normalize("  Ana.Costa@StudyMatch.PT "));
    }

    @Test
    @DisplayName("A free e-mail is returned normalized, after looking in the three kinds of account")
    void freeEmail() {
        // No account uses nova@studymatch.pt (the mocks return null)
        String email = accountEmails.checkAvailable(" Nova@StudyMatch.pt", AccountType.ADMIN, null);

        // Returned in the stored form, and searched in that form among admins, teachers and students
        assertEquals("nova@studymatch.pt", email);
        verify(adminRepository).findByEmailAdmin("nova@studymatch.pt");
        verify(teacherRepository).findByEmailTeacher("nova@studymatch.pt");
        verify(studentRepository).findByEmailStudent("nova@studymatch.pt");
    }

    @Test
    @DisplayName("An e-mail used by an admin, a teacher or a student is refused with 409 naming the kind of account")
    void usedEmailIsRefused() {
        // One e-mail per kind of account
        when(adminRepository.findByEmailAdmin("admin@x.pt")).thenReturn(new Admin(1L, "Admin", "admin@x.pt", "hash"));
        when(teacherRepository.findByEmailTeacher("rui@x.pt")).thenReturn(new Teacher(2L, "Rui", "rui@x.pt"));
        when(studentRepository.findByEmailStudent("ana@x.pt")).thenReturn(new Student(3L, "2024003", "Ana", "ana@x.pt", 2024));

        // Creating a new admin with each of them: 409, and the message says who has the e-mail
        ResponseStatusException byAdmin = assertThrows(ResponseStatusException.class,
                () -> accountEmails.checkAvailable("admin@x.pt", AccountType.ADMIN, null));
        assertEquals(HttpStatus.CONFLICT, byAdmin.getStatusCode());
        assertEquals("Já existe um administrador com o email admin@x.pt", byAdmin.getReason());
        assertEquals("Já existe um docente com o email rui@x.pt", assertThrows(ResponseStatusException.class,
                () -> accountEmails.checkAvailable("rui@x.pt", AccountType.ADMIN, null)).getReason());
        assertEquals("Já existe um estudante com o email ana@x.pt", assertThrows(ResponseStatusException.class,
                () -> accountEmails.checkAvailable("ana@x.pt", AccountType.ADMIN, null)).getReason());
    }

    @Test
    @DisplayName("When editing, an account keeps its own e-mail")
    void ownEmailWhenEditing() {
        // Teacher 2 already has rui@x.pt
        when(teacherRepository.findByEmailTeacher("rui@x.pt")).thenReturn(new Teacher(2L, "Rui", "rui@x.pt"));

        // Editing teacher 2 without changing the e-mail is allowed
        assertEquals("rui@x.pt", accountEmails.checkAvailable("rui@x.pt", AccountType.TEACHER, 2L));
        // Another teacher (id 5) cannot take it
        assertThrows(ResponseStatusException.class,
                () -> accountEmails.checkAvailable("rui@x.pt", AccountType.TEACHER, 5L));
    }

    @Test
    @DisplayName("The same id in another kind of account does not count as the account being edited")
    void sameIdOtherKindIsRefused() {
        // Student 2 has ana@x.pt; teacher 2 is a different person with the same id number
        when(studentRepository.findByEmailStudent("ana@x.pt")).thenReturn(new Student(2L, "2024002", "Ana", "ana@x.pt", 2024));

        // Editing teacher 2 with the student's e-mail is refused: ids only identify an account within its kind
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> accountEmails.checkAvailable("ana@x.pt", AccountType.TEACHER, 2L));
        assertEquals("Já existe um estudante com o email ana@x.pt", ex.getReason());
    }
}
