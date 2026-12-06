package com.studymatch.studymatch.service;

import com.studymatch.studymatch.model.Admin;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.repository.AdminRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

/**
 * The e-mail is unique across every kind of account (issue #107). Login ({@link AuthService}) looks for the
 * e-mail among the administrators, then the teachers, then the students, so the same e-mail in two accounts
 * would always log into the first one. Administrators, teachers and students all check their e-mail here.
 */
@Service
public class AccountEmails {

    /** The kind of account being created or edited. */
    public enum AccountType { ADMIN, TEACHER, STUDENT }

    private final AdminRepository adminRepository;
    private final TeacherRepository teacherRepository;
    private final StudentRepository studentRepository;

    /**
     * Receives the repositories of the three kinds of account.
     */
    public AccountEmails(AdminRepository adminRepository, TeacherRepository teacherRepository,
                         StudentRepository studentRepository) {
        this.adminRepository = adminRepository;
        this.teacherRepository = teacherRepository;
        this.studentRepository = studentRepository;
    }

    /**
     * The e-mail as it is stored: without surrounding spaces and in lower case.
     */
    public static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Returns the normalized e-mail, or fails with 409 if any other account already uses it.
     * {@code ownType} and {@code ownId} identify the account being edited, which may keep its own e-mail;
     * {@code ownId} is null when creating.
     *
     * @throws ResponseStatusException 409 with a message saying which kind of account uses the e-mail
     */
    @Transactional(readOnly = true)
    public String checkAvailable(String email, AccountType ownType, Long ownId) {
        String normalized = normalize(email);

        Admin admin = adminRepository.findByEmailAdmin(normalized);
        if (admin != null && !isSelf(AccountType.ADMIN, admin.getIdAdmin(), ownType, ownId)) {
            throw conflict("um administrador", normalized);
        }
        Teacher teacher = teacherRepository.findByEmailTeacher(normalized);
        if (teacher != null && !isSelf(AccountType.TEACHER, teacher.getIdTeacher(), ownType, ownId)) {
            throw conflict("um docente", normalized);
        }
        Student student = studentRepository.findByEmailStudent(normalized);
        if (student != null && !isSelf(AccountType.STUDENT, student.getIdStudent(), ownType, ownId)) {
            throw conflict("um estudante", normalized);
        }
        return normalized;
    }

    /** True if the account found is the one being edited. */
    private static boolean isSelf(AccountType foundType, Long foundId, AccountType ownType, Long ownId) {
        return ownId != null && foundType == ownType && ownId.equals(foundId);
    }

    private static ResponseStatusException conflict(String owner, String email) {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Já existe " + owner + " com o email " + email);
    }
}
