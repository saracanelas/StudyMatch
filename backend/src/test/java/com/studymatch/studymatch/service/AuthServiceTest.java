package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.model.*;
import com.studymatch.studymatch.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthServiceTest {

    private AdminRepository adminRepository;
    private TeacherRepository teacherRepository;
    private StudentRepository studentRepository;
    private AuthService service;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @BeforeEach
    void setUp() {
        adminRepository = Mockito.mock(AdminRepository.class);
        teacherRepository = Mockito.mock(TeacherRepository.class);
        studentRepository = Mockito.mock(StudentRepository.class);
        service = new AuthService(adminRepository, teacherRepository, studentRepository);
    }

    private Teacher teacher(String raw) {
        Teacher t = new Teacher(7L, "Rui Silva", "rui@studymatch.pt");
        t.setPasswordTeacher(encoder.encode(raw));
        return t;
    }

    private Student student(String raw) {
        Student s = new Student(11L, "2024001", "Ana Costa", "ana@studymatch.pt", 2024);
        s.setPasswordStudent(encoder.encode(raw));
        return s;
    }

    @Test
    void adminLogin() {
        when(adminRepository.findByEmailAdmin("admin@studymatch.pt"))
                .thenReturn(new Admin(1L, "Admin", "admin@studymatch.pt", encoder.encode("secret123")));
        assertEquals(Optional.of(new AuthResult(UserRole.ADMIN, 1L, "Admin", "admin@studymatch.pt")),
                service.login("admin@studymatch.pt", "secret123"));
    }

    @Test
    void teacherLogin() {
        when(teacherRepository.findByEmailTeacher("rui@studymatch.pt")).thenReturn(teacher("secret123"));
        assertEquals(Optional.of(new AuthResult(UserRole.TEACHER, 7L, "Rui Silva", "rui@studymatch.pt")),
                service.login("rui@studymatch.pt", "secret123"));
    }

    @Test
    void studentLoginReturnsStudentNumber() {
        when(studentRepository.findByEmailStudent("ana@studymatch.pt")).thenReturn(student("secret123"));
        assertEquals(Optional.of(new AuthResult(UserRole.STUDENT, 11L, "Ana Costa", "ana@studymatch.pt", "2024001")),
                service.login("ana@studymatch.pt", "secret123"));
    }

    @Test
    void emailIsNormalizedForTeachersAndStudents() {
        when(teacherRepository.findByEmailTeacher("rui@studymatch.pt")).thenReturn(teacher("secret123"));
        assertEquals(UserRole.TEACHER, service.login("  Rui@StudyMatch.PT ", "secret123").orElseThrow().role());
    }

    @Test
    void wrongPasswordOrUnknownEmailReturnsEmpty() {
        when(studentRepository.findByEmailStudent("ana@studymatch.pt")).thenReturn(student("secret123"));
        assertTrue(service.login("ana@studymatch.pt", "wrong").isEmpty());
        assertTrue(service.login("nobody@studymatch.pt", "secret123").isEmpty());
    }

    @Test
    void userWithoutPasswordCannotLogIn() {
        when(studentRepository.findByEmailStudent("ana@studymatch.pt"))
                .thenReturn(new Student(11L, "2024001", "Ana Costa", "ana@studymatch.pt", 2024));
        assertTrue(service.login("ana@studymatch.pt", "secret123").isEmpty());
    }

    @Test
    void blankOrNullInputsNeverReachTheDatabase() {
        assertTrue(service.login(null, "x").isEmpty());
        assertTrue(service.login("a@b.pt", "  ").isEmpty());
        verifyNoInteractions(adminRepository, teacherRepository, studentRepository);
    }

    @Test
    void inactiveTeacherWithRightPasswordIsRefusedWith403() {
        // Rui's credentials are right, but the administrator deactivated him
        Teacher rui = teacher("secret123");
        rui.setActive(false);
        when(teacherRepository.findByEmailTeacher("rui@studymatch.pt")).thenReturn(rui);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.login("rui@studymatch.pt", "secret123"));

        // 403 with a message that explains why, instead of "wrong password"
        assertEquals(HttpStatus.FORBIDDEN, e.getStatusCode());
        assertEquals(AuthService.INACTIVE_TEACHER_MESSAGE, e.getReason());
    }

    @Test
    void inactiveTeacherWithWrongPasswordGetsTheUsualAnswer() {
        // Same inactive teacher, wrong password
        Teacher rui = teacher("secret123");
        rui.setActive(false);
        when(teacherRepository.findByEmailTeacher("rui@studymatch.pt")).thenReturn(rui);

        // Just "wrong credentials": without the password nobody learns the account is inactive
        assertTrue(service.login("rui@studymatch.pt", "wrong").isEmpty());
    }

    @Test
    void inactiveStudentWithRightPasswordIsRefusedWith403() {
        // Ana's credentials are right, but the administrator deactivated her
        Student ana = student("secret123");
        ana.setActive(false);
        when(studentRepository.findByEmailStudent("ana@studymatch.pt")).thenReturn(ana);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.login("ana@studymatch.pt", "secret123"));

        // 403 with a message that explains why, instead of "wrong password"
        assertEquals(HttpStatus.FORBIDDEN, e.getStatusCode());
        assertEquals(AuthService.INACTIVE_STUDENT_MESSAGE, e.getReason());
    }

    @Test
    void inactiveStudentWithWrongPasswordGetsTheUsualAnswer() {
        // Same inactive student, wrong password
        Student ana = student("secret123");
        ana.setActive(false);
        when(studentRepository.findByEmailStudent("ana@studymatch.pt")).thenReturn(ana);

        // Just "wrong credentials": without the password nobody learns the account is inactive
        assertTrue(service.login("ana@studymatch.pt", "wrong").isEmpty());
    }
}
