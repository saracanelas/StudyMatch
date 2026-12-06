package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.AdminRequest;
import com.studymatch.studymatch.dto.AdminResponse;
import com.studymatch.studymatch.dto.AdminUpdateRequest;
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

    /**
     * Changes the name, the e-mail and, when one is given, the password of an administrator (issue #112), with the
     * same rules as creating one: 400 for a short password, 409 for an e-mail used by another account, 404 if the
     * administrator does not exist. Everything is checked before anything changes. A blank password keeps the
     * current one.
     */
    @Transactional
    public AdminResponse updateAdmin(Long id, AdminUpdateRequest request) {
        Admin admin = findAdminOrThrow(id);
        String newPassword = PasswordPolicy.isProvided(request.passwordAdmin())
                ? PasswordPolicy.validated(request.passwordAdmin())
                : null;
        String email = accountEmails.checkAvailable(request.emailAdmin(), AccountEmails.AccountType.ADMIN, id);

        admin.setNameAdmin(request.nameAdmin().trim());
        admin.setEmailAdmin(email);
        if (newPassword != null) {
            admin.setPasswordAdmin(passwordEncoder.encode(newPassword));
        }
        return AdminResponse.from(admin); // saved automatically when the transaction ends
    }

    /**
     * Deletes an administrator (issue #112), so they can no longer log in. The platform never stays without an
     * administrator, and nobody loses their access by mistake:
     * <ul>
     *     <li>404 if the administrator does not exist;</li>
     *     <li>409 if it is the account of the administrator doing it ({@code currentAdminId}): another
     *     administrator has to delete it;</li>
     *     <li>409 if it is the last administrator.</li>
     * </ul>
     * The administrators are locked while they are counted, so two administrators deleting each other at the
     * same time cannot both succeed: the second one waits and then finds only one administrator left.
     */
    @Transactional
    public void deleteAdmin(Long id, Long currentAdminId) {
        List<Admin> admins = adminRepository.findAllForUpdate();
        Admin admin = admins.stream()
                .filter(candidate -> candidate.getIdAdmin().equals(id))
                .findFirst()
                .orElseThrow(() -> notFound(id));

        if (id.equals(currentAdminId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Não pode eliminar a sua própria conta. Tem de ser outro administrador a fazê-lo");
        }
        if (admins.size() <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Não é possível eliminar o último administrador");
        }
        adminRepository.delete(admin);
    }

    private Admin findAdminOrThrow(Long id) {
        return adminRepository.findById(id).orElseThrow(() -> notFound(id));
    }

    private static ResponseStatusException notFound(Long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Administrador " + id + " não encontrado");
    }
}
