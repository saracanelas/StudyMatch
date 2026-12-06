package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.AdminRequest;
import com.studymatch.studymatch.dto.AdminResponse;
import com.studymatch.studymatch.dto.AdminUpdateRequest;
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
import java.util.Optional;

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

    // ---------- Editing (issue #112) ----------

    @Test
    @DisplayName("Editing an admin changes the name and the normalized e-mail and keeps the password when none is sent")
    void updateAdminKeepsPassword() {
        // Admin 2 exists with the stored hash
        Admin stored = storedAdmin(2L, "maria@studymatch.pt");
        when(repository.findById(2L)).thenReturn(Optional.of(stored));

        AdminResponse updated = service.updateAdmin(2L,
                new AdminUpdateRequest("  Maria Silva ", " Maria.Silva@StudyMatch.pt", "  "));

        // Name trimmed, e-mail trimmed and in lower case
        assertEquals(new AdminResponse(2L, "Maria Silva", "maria.silva@studymatch.pt"), updated);
        // A blank password keeps the current one
        assertEquals("stored-hash", stored.getPasswordAdmin());
    }

    @Test
    @DisplayName("Editing an admin with a new password stores it hashed")
    void updateAdminChangesPassword() {
        Admin stored = storedAdmin(2L, "maria@studymatch.pt");
        when(repository.findById(2L)).thenReturn(Optional.of(stored));

        service.updateAdmin(2L, new AdminUpdateRequest("Maria", "maria@studymatch.pt", "nova-password"));

        // The new password is stored as a bcrypt hash, never in plain text
        assertNotEquals("nova-password", stored.getPasswordAdmin());
        assertTrue(new BCryptPasswordEncoder().matches("nova-password", stored.getPasswordAdmin()));
    }

    @Test
    @DisplayName("An admin can keep their own e-mail when editing")
    void updateAdminKeepsOwnEmail() {
        // The e-mail found belongs to the admin being edited, so it is not a conflict
        Admin stored = storedAdmin(2L, "maria@studymatch.pt");
        when(repository.findById(2L)).thenReturn(Optional.of(stored));
        when(repository.findByEmailAdmin("maria@studymatch.pt")).thenReturn(stored);

        AdminResponse updated = service.updateAdmin(2L, new AdminUpdateRequest("Maria Silva", "maria@studymatch.pt"));

        assertEquals("Maria Silva", updated.nameAdmin());
    }

    @Test
    @DisplayName("Editing an admin with the e-mail of another admin, a teacher or a student returns 409 and changes nothing")
    void updateAdminEmailConflict() {
        Admin stored = storedAdmin(2L, "maria@studymatch.pt");
        when(repository.findById(2L)).thenReturn(Optional.of(stored));
        // One e-mail of each kind of account
        when(repository.findByEmailAdmin("joao@studymatch.pt")).thenReturn(storedAdmin(3L, "joao@studymatch.pt"));
        when(teacherRepository.findByEmailTeacher("rui@studymatch.pt"))
                .thenReturn(new Teacher(2L, "Rui", "rui@studymatch.pt"));
        when(studentRepository.findByEmailStudent("ana@studymatch.pt"))
                .thenReturn(new Student(2L, "2024002", "Ana", "ana@studymatch.pt", 2024));

        // Each one is refused with 409 and a message saying who uses it
        assertEquals("Já existe um administrador com o email joao@studymatch.pt", assertThrows(ResponseStatusException.class,
                () -> service.updateAdmin(2L, new AdminUpdateRequest("Maria", "joao@studymatch.pt"))).getReason());
        // Same id (2) as the teacher and the student, but a different kind of account: still a conflict
        assertEquals("Já existe um docente com o email rui@studymatch.pt", assertThrows(ResponseStatusException.class,
                () -> service.updateAdmin(2L, new AdminUpdateRequest("Maria", "rui@studymatch.pt"))).getReason());
        assertEquals("Já existe um estudante com o email ana@studymatch.pt", assertThrows(ResponseStatusException.class,
                () -> service.updateAdmin(2L, new AdminUpdateRequest("Maria", "ana@studymatch.pt"))).getReason());

        // The admin was left as it was
        assertEquals("maria@studymatch.pt", stored.getEmailAdmin());
        assertEquals("Maria", stored.getNameAdmin());
    }

    @Test
    @DisplayName("Editing an admin with a short password returns 400 and changes nothing")
    void updateAdminShortPassword() {
        Admin stored = storedAdmin(2L, "maria@studymatch.pt");
        when(repository.findById(2L)).thenReturn(Optional.of(stored));

        // "curta" has fewer than 8 characters
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.updateAdmin(2L, new AdminUpdateRequest("Outro Nome", "maria@studymatch.pt", "curta")));

        // 400 with the PasswordPolicy message; the name and the password stay as they were
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals("A palavra-passe tem de ter pelo menos 8 caracteres", ex.getReason());
        assertEquals("Maria", stored.getNameAdmin());
        assertEquals("stored-hash", stored.getPasswordAdmin());
    }

    @Test
    @DisplayName("Editing an admin that does not exist returns 404")
    void updateAdminNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.updateAdmin(99L, new AdminUpdateRequest("Maria", "maria@studymatch.pt")));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        assertEquals("Administrador 99 não encontrado", ex.getReason());
    }

    // ---------- Deleting (issue #112) ----------

    @Test
    @DisplayName("An admin deletes another admin")
    void deleteAdmin() {
        // Two admins: 1 is logged in and deletes 2
        Admin other = storedAdmin(2L, "joao@studymatch.pt");
        when(repository.findAllForUpdate()).thenReturn(List.of(storedAdmin(1L, "maria@studymatch.pt"), other));

        service.deleteAdmin(2L, 1L);

        verify(repository).delete(other);
    }

    @Test
    @DisplayName("Deleting an admin counts the admins with the locking query, not with an unlocked one")
    void deleteAdminUsesLockingQuery() {
        when(repository.findAllForUpdate()).thenReturn(List.of(
                storedAdmin(1L, "maria@studymatch.pt"), storedAdmin(2L, "joao@studymatch.pt")));

        service.deleteAdmin(2L, 1L);

        // The admins are read locked (SELECT ... FOR UPDATE), so two deletions at once are done one after the other
        verify(repository).findAllForUpdate();
        verify(repository, never()).findAll();
        verify(repository, never()).count();
    }

    @Test
    @DisplayName("An admin cannot delete their own account (409), even when there are other admins")
    void deleteOwnAccount() {
        when(repository.findAllForUpdate()).thenReturn(List.of(
                storedAdmin(1L, "maria@studymatch.pt"), storedAdmin(2L, "joao@studymatch.pt")));

        // Admin 1 tries to delete admin 1
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.deleteAdmin(1L, 1L));

        // 409: another admin has to do it, and nothing is deleted
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertEquals("Não pode eliminar a sua própria conta. Tem de ser outro administrador a fazê-lo", ex.getReason());
        verify(repository, never()).delete(any());
    }

    @Test
    @DisplayName("The last admin cannot be deleted (409)")
    void deleteLastAdmin() {
        // Only admin 2 exists; the request comes from a session whose admin is no longer in the database (id 1)
        when(repository.findAllForUpdate()).thenReturn(List.of(storedAdmin(2L, "joao@studymatch.pt")));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.deleteAdmin(2L, 1L));

        // 409 with the message of the issue, and the platform keeps its administrator
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertEquals("Não é possível eliminar o último administrador", ex.getReason());
        verify(repository, never()).delete(any());
    }

    @Test
    @DisplayName("Deleting an admin that does not exist returns 404")
    void deleteAdminNotFound() {
        when(repository.findAllForUpdate()).thenReturn(List.of(
                storedAdmin(1L, "maria@studymatch.pt"), storedAdmin(2L, "joao@studymatch.pt")));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.deleteAdmin(99L, 1L));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(repository, never()).delete(any());
    }
}
