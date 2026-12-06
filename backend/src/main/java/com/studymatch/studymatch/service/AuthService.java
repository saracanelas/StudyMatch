package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.model.Admin;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.model.UserRole;
import com.studymatch.studymatch.repository.AdminRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.TeacherRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.Optional;

@Service
public class AuthService {

    /** Shown to a deactivated teacher, when logging in and when their open session is ended. */
    public static final String INACTIVE_TEACHER_MESSAGE =
            "A sua conta de docente está desativada. Contacte a administração.";

    /** Shown to a deactivated student, when logging in and when their open session is ended. */
    public static final String INACTIVE_STUDENT_MESSAGE =
            "A tua conta de estudante está desativada. Contacta a administração.";

    private final AdminRepository adminRepository;
    private final TeacherRepository teacherRepository;
    private final StudentRepository studentRepository;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AuthService(AdminRepository adminRepository,
                       TeacherRepository teacherRepository,
                       StudentRepository studentRepository) {
        this.adminRepository = adminRepository;
        this.teacherRepository = teacherRepository;
        this.studentRepository = studentRepository;
    }

    /**
     * Checks the credentials of any kind of account. Empty if they are wrong.
     *
     * @throws ResponseStatusException 403 if the credentials are right but belong to a deactivated teacher or student
     */
    public Optional<AuthResult> login(String email, String password) {
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            return Optional.empty();
        }

        String trimmedEmail = email.trim();
        String normalizedEmail = trimmedEmail.toLowerCase(Locale.ROOT);

        Admin admin = adminRepository.findByEmailAdmin(trimmedEmail);
        if (admin != null && matches(password, admin.getPasswordAdmin())) {
            return Optional.of(new AuthResult(UserRole.ADMIN, admin.getIdAdmin(),
                    admin.getNameAdmin(), admin.getEmailAdmin()));
        }

        Teacher teacher = teacherRepository.findByEmailTeacher(normalizedEmail);
        if (teacher != null && matches(password, teacher.getPasswordTeacher())) {
            // Only said after the right password, so it does not reveal which e-mails belong to inactive teachers
            if (!teacher.isActive()) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, INACTIVE_TEACHER_MESSAGE);
            }
            return Optional.of(new AuthResult(UserRole.TEACHER, teacher.getIdTeacher(),
                    teacher.getNameTeacher(), teacher.getEmailTeacher()));
        }

        Student student = studentRepository.findByEmailStudent(normalizedEmail);
        if (student != null && matches(password, student.getPasswordStudent())) {
            // Only said after the right password
            if (!student.isActive()) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, INACTIVE_STUDENT_MESSAGE);
            }
            return Optional.of(new AuthResult(UserRole.STUDENT, student.getIdStudent(),
                    student.getNameStudent(), student.getEmailStudent(), student.getNumberStudent()));
        }

        return Optional.empty();
    }

    private boolean matches(String rawPassword, String storedHash) {
        return storedHash != null && !storedHash.isBlank() && passwordEncoder.matches(rawPassword, storedHash);
    }
}