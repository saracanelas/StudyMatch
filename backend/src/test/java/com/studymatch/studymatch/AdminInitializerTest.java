package com.studymatch.studymatch;

import com.studymatch.studymatch.model.Admin;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.repository.AdminRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import com.studymatch.studymatch.service.AccountEmails;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests of the creation of the first administrator (issue #121), with the real e-mail check over mocked
 * repositories of the three kinds of account.
 */
class AdminInitializerTest {

    private static final String PASSWORD = "Password123";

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

    private AdminInitializer initializer(String name, String email, String password) {
        return new AdminInitializer(adminRepository, accountEmails, name, email, password);
    }

    /** The administrator saved by the initializer (fails if none was saved). */
    private Admin savedAdmin() {
        ArgumentCaptor<Admin> captor = ArgumentCaptor.forClass(Admin.class);
        verify(adminRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("With no administrator, the first one is created with a normalized e-mail and a hashed password")
    void firstAdminIsCreated() {
        // Empty database: no administrator yet; the e-mail comes with spaces and capitals
        when(adminRepository.count()).thenReturn(0L);

        initializer("Direção", "  Admin@StudyMatch.pt ", PASSWORD).initializeAdmin();

        // Saved with the name, the e-mail as it is stored (trimmed, lower case) and the password encoded
        Admin saved = savedAdmin();
        assertEquals("Direção", saved.getNameAdmin());
        assertEquals("admin@studymatch.pt", saved.getEmailAdmin());
        assertNotEquals(PASSWORD, saved.getPasswordAdmin());
        assertTrue(new BCryptPasswordEncoder().matches(PASSWORD, saved.getPasswordAdmin()));
    }

    @Test
    @DisplayName("With any administrator already there, nobody is created (a deleted one does not come back)")
    void existingAdminsAreLeftAlone() {
        // admin@studymatch.pt was deleted in the platform, but another administrator remains
        when(adminRepository.count()).thenReturn(1L);
        when(adminRepository.findByEmailAdmin("admin@studymatch.pt")).thenReturn(null);

        initializer("Admin", "admin@studymatch.pt", PASSWORD).initializeAdmin();

        // The deleted administrator is not created again
        verify(adminRepository, never()).save(any());
    }

    @Test
    @DisplayName("Without ADMIN_EMAIL or ADMIN_PASSWORD and no administrator, nothing is created and the start goes on")
    void missingVariablesOnlyWarn() {
        // No administrator, and one of the two variables is empty or missing
        when(adminRepository.count()).thenReturn(0L);

        // No exception (only a warning in the log) and nothing saved, for each case
        assertDoesNotThrow(() -> initializer("Admin", "", PASSWORD).initializeAdmin());
        assertDoesNotThrow(() -> initializer("Admin", "admin@studymatch.pt", "  ").initializeAdmin());
        assertDoesNotThrow(() -> initializer("Admin", null, null).initializeAdmin());
        verify(adminRepository, never()).save(any());
    }

    @Test
    @DisplayName("A password shorter than the policy stops the start with a clear message")
    void shortPasswordStopsTheStart() {
        // No administrator, and a 5-character password
        when(adminRepository.count()).thenReturn(0L);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> initializer("Admin", "admin@studymatch.pt", "curta").initializeAdmin());

        // The message names the variables and the rule broken, and nothing is saved
        assertTrue(ex.getMessage().contains("ADMIN_PASSWORD"));
        assertTrue(ex.getMessage().contains("pelo menos 8 caracteres"));
        verify(adminRepository, never()).save(any());
    }

    @Test
    @DisplayName("An e-mail already used by a teacher or a student stops the start with a clear message")
    void emailOfAnotherAccountStopsTheStart() {
        // No administrator; rui@studymatch.pt is a teacher and ana@studymatch.pt a student
        when(adminRepository.count()).thenReturn(0L);
        when(teacherRepository.findByEmailTeacher("rui@studymatch.pt")).thenReturn(new Teacher(3L, "Rui", "rui@studymatch.pt"));
        when(studentRepository.findByEmailStudent("ana@studymatch.pt"))
                .thenReturn(new Student(4L, "2024001", "Ana", "ana@studymatch.pt", 2024));

        IllegalStateException teacherEmail = assertThrows(IllegalStateException.class,
                () -> initializer("Admin", "Rui@studymatch.pt", PASSWORD).initializeAdmin());
        IllegalStateException studentEmail = assertThrows(IllegalStateException.class,
                () -> initializer("Admin", "ana@studymatch.pt", PASSWORD).initializeAdmin());

        // Each message says which kind of account has the e-mail (found after normalizing it), and nothing is saved
        assertTrue(teacherEmail.getMessage().contains("Já existe um docente com o email rui@studymatch.pt"));
        assertTrue(studentEmail.getMessage().contains("Já existe um estudante com o email ana@studymatch.pt"));
        verify(adminRepository, never()).save(any());
    }

    @Test
    @DisplayName("An e-mail that is not valid stops the start")
    void invalidEmailStopsTheStart() {
        // No administrator, and an e-mail without a domain
        when(adminRepository.count()).thenReturn(0L);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> initializer("Admin", "admin", PASSWORD).initializeAdmin());

        // The message shows the e-mail given, and nothing is saved
        assertTrue(ex.getMessage().contains("o email \"admin\" não é válido"));
        verify(adminRepository, never()).save(any());
    }

    @Test
    @DisplayName("The e-mail check accepts normal addresses and refuses malformed ones")
    void emailFormat() {
        // Valid: one @, and a domain with at least one dot (subdomains included)
        assertTrue(AdminInitializer.isValidEmail("admin@studymatch.pt"));
        assertTrue(AdminInitializer.isValidEmail("ana.silva+admin@alunos.studymatch.pt"));
        // Invalid: no domain, no dot in the domain, two @, a space, and a domain that starts with a dot
        assertFalse(AdminInitializer.isValidEmail("admin"));
        assertFalse(AdminInitializer.isValidEmail("admin@localhost"));
        assertFalse(AdminInitializer.isValidEmail("admin@@studymatch.pt"));
        assertFalse(AdminInitializer.isValidEmail("ad min@studymatch.pt"));
        assertFalse(AdminInitializer.isValidEmail("admin@.studymatch.pt"));
    }

    @Test
    @DisplayName("The e-mail check answers quickly even for a long malformed text (no catastrophic backtracking)")
    void emailCheckIsFastOnLongInput() {
        // A domain made of many "a." parts that ends in a space, so it is invalid only at the very end.
        // The previous regex tried every way of splitting the dots before failing: about 1.8 s for this text
        String malformed = "admin@" + "a.".repeat(20_000) + " ";

        // It must be refused, and in well under a second
        assertTimeoutPreemptively(Duration.ofSeconds(1),
                () -> assertFalse(AdminInitializer.isValidEmail(malformed)));
    }

    @Test
    @DisplayName("Without ADMIN_NAME the first administrator is called \"Administrador\"")
    void blankNameUsesDefault() {
        // No administrator, and an empty name
        when(adminRepository.count()).thenReturn(0L);

        initializer(" ", "admin@studymatch.pt", PASSWORD).initializeAdmin();

        // The default name is used
        assertEquals("Administrador", savedAdmin().getNameAdmin());
    }
}
