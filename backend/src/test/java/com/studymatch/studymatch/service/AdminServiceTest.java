package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.AdminRequest;
import com.studymatch.studymatch.dto.AdminResponse;
import com.studymatch.studymatch.model.Admin;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.repository.AdminRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminServiceTest {

    private AdminRepository repository;
    private TeacherRepository teacherRepository;
    private StudentRepository studentRepository;
    private AdminService service;

    @BeforeEach
    void setUp() {
        repository = Mockito.mock(AdminRepository.class);
        teacherRepository = Mockito.mock(TeacherRepository.class);
        studentRepository = Mockito.mock(StudentRepository.class);
        // The real e-mail check, over the mocked repositories of the three kinds of account
        service = new AdminService(repository, new AccountEmails(repository, teacherRepository, studentRepository));
    }

    private AdminRequest newRequest(String email) {
        return new AdminRequest("Maria", email, "plain-password");
    }

    private Admin storedAdmin(Long id, String email) {
        return new Admin(id, "Maria", email, "stored-hash");
    }

    @Test
    @DisplayName("Creating an admin hashes the password before saving")
    void createAdminHashesPassword() {
        when(repository.findByEmailAdmin("maria@studymatch.pt")).thenReturn(null);
        when(repository.save(any(Admin.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminResponse saved = service.createAdmin(newRequest("maria@studymatch.pt"));

        ArgumentCaptor<Admin> captor = ArgumentCaptor.forClass(Admin.class);
        verify(repository).save(captor.capture());
        String stored = captor.getValue().getPasswordAdmin();
        assertNotEquals("plain-password", stored);
        assertTrue(new BCryptPasswordEncoder().matches("plain-password", stored));
        assertEquals("maria@studymatch.pt", saved.emailAdmin());
    }

    @Test
    @DisplayName("Creating an admin with an existing email returns 409 and does not save")
    void duplicateEmailThrowsConflict() {
        when(repository.findByEmailAdmin("maria@studymatch.pt")).thenReturn(storedAdmin(1L, "maria@studymatch.pt"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.createAdmin(newRequest("maria@studymatch.pt")));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("Creating an admin with a short password returns 400 and does not save, like teachers and students")
    void shortPasswordIsRefused() {
        // "curta" has 5 characters; PasswordPolicy asks for at least 8
        AdminRequest request = new AdminRequest("Maria", "maria@studymatch.pt", "curta");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.createAdmin(request));

        // 400 with the same Portuguese message teachers and students get, and nothing is saved
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals("A palavra-passe tem de ter pelo menos 8 caracteres", ex.getReason());
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("Creating an admin stores the e-mail trimmed and in lower case, and the name trimmed")
    void emailIsNormalized() {
        when(repository.save(any(Admin.class))).thenAnswer(inv -> inv.getArgument(0));
        // E-mail typed with spaces and capitals, name with spaces
        AdminRequest request = new AdminRequest("  Maria  ", "  Maria.Silva@StudyMatch.pt ", "plain-password");

        AdminResponse saved = service.createAdmin(request);

        // Stored like the teachers' and students' e-mails, so login (which lower-cases) finds it
        assertEquals("maria.silva@studymatch.pt", saved.emailAdmin());
        assertEquals("Maria", saved.nameAdmin());
        // The duplicate check was done with the normalized e-mail
        verify(repository).findByEmailAdmin("maria.silva@studymatch.pt");
    }

    @Test
    @DisplayName("Creating an admin with the e-mail of a teacher or a student returns 409 and does not save")
    void emailOfTeacherOrStudentThrowsConflict() {
        // rui@studymatch.pt is a teacher's e-mail: with a second account, login would always enter as admin
        when(teacherRepository.findByEmailTeacher("rui@studymatch.pt"))
                .thenReturn(new Teacher(2L, "Rui", "rui@studymatch.pt"));
        ResponseStatusException byTeacher = assertThrows(ResponseStatusException.class,
                () -> service.createAdmin(newRequest("rui@studymatch.pt")));
        // 409 with a Portuguese message saying who uses it
        assertEquals(HttpStatus.CONFLICT, byTeacher.getStatusCode());
        assertEquals("Já existe um docente com o email rui@studymatch.pt", byTeacher.getReason());

        // ana@studymatch.pt is a student's e-mail
        when(studentRepository.findByEmailStudent("ana@studymatch.pt"))
                .thenReturn(new Student(5L, "2024005", "Ana", "ana@studymatch.pt", 2024));
        ResponseStatusException byStudent = assertThrows(ResponseStatusException.class,
                () -> service.createAdmin(newRequest("ana@studymatch.pt")));
        assertEquals("Já existe um estudante com o email ana@studymatch.pt", byStudent.getReason());

        // No admin is saved in either case
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("A database integrity error is translated to 409")
    void integrityViolationThrowsConflict() {
        when(repository.findByEmailAdmin(any())).thenReturn(null);
        when(repository.save(any(Admin.class))).thenThrow(new DataIntegrityViolationException("duplicate"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.createAdmin(newRequest("maria@studymatch.pt")));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    @DisplayName("getAllAdmins returns the repository content as responses")
    void getAllAdminsReturnsRepositoryContent() {
        when(repository.findAll()).thenReturn(List.of(
                storedAdmin(1L, "a@studymatch.pt"), storedAdmin(2L, "b@studymatch.pt")));

        assertEquals(List.of(
                        new AdminResponse(1L, "Maria", "a@studymatch.pt"),
                        new AdminResponse(2L, "Maria", "b@studymatch.pt")),
                service.getAllAdmins());
    }

    @Test
    @DisplayName("getAllAdmins returns an empty list when there are no admins")
    void getAllAdminsEmpty() {
        when(repository.findAll()).thenReturn(List.of());

        assertTrue(service.getAllAdmins().isEmpty());
    }
}
