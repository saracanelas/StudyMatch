package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.AdminRequest;
import com.studymatch.studymatch.dto.AdminResponse;
import com.studymatch.studymatch.model.Admin;
import com.studymatch.studymatch.repository.AdminRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AdminService {

    private final AdminRepository adminRepository;
    private final AccountEmails accountEmails;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    /**
     * Receives the repository of administrators and the check that keeps e-mails unique across every kind
     * of account.
     */
    public AdminService(AdminRepository adminRepository, AccountEmails accountEmails) {
        this.adminRepository = adminRepository;
        this.accountEmails = accountEmails;
    }

    /**
     * Creates an administrator, with the same rules as teachers and students (issue #107): the password follows
     * {@link PasswordPolicy} (400 if it is too short) and the e-mail is normalized and must not be used by any
     * administrator, teacher or student (409).
     */
    @Transactional
    public AdminResponse createAdmin(AdminRequest request) {
        String password = PasswordPolicy.validated(request.passwordAdmin());
        String email = accountEmails.checkAvailable(request.emailAdmin(), AccountEmails.AccountType.ADMIN, null);
        Admin admin = new Admin(null, request.nameAdmin().trim(), email, passwordEncoder.encode(password));

        try {
            return AdminResponse.from(adminRepository.save(admin));
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Não foi possível criar o administrador"
            );
        }
    }

    /**
     * Returns every administrator, without the passwords.
     */
    @Transactional(readOnly = true)
    public List<AdminResponse> getAllAdmins() {
        return adminRepository.findAll().stream().map(AdminResponse::from).toList();
    }
}
