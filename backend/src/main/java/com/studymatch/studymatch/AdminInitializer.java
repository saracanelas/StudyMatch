package com.studymatch.studymatch;

import com.studymatch.studymatch.model.Admin;
import com.studymatch.studymatch.repository.AdminRepository;
import com.studymatch.studymatch.service.AccountEmails;
import com.studymatch.studymatch.service.PasswordPolicy;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.regex.Pattern;

/**
 * Creates the first administrator of a new installation (for example, a school starting with an empty database),
 * from ADMIN_NAME, ADMIN_EMAIL and ADMIN_PASSWORD (issue #121).
 *
 * The administrator is created only when there is no administrator at all: once one exists the platform is
 * managed from its own pages, and an administrator deleted there is not created again on the next start.
 * The e-mail and the password follow the same rules as creating an administrator in the platform (#107). If they
 * break them, the application does not start, with a message saying why: it must never start in silence without
 * any administrator.
 */
@Component
public class AdminInitializer {

    private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);
    // The first part of the domain cannot contain dots, so there is only one way to split the text: the check takes
    // linear time. The previous version ([^\\s@]+ before the dot) backtracked on long malformed texts (SonarQube S8786)
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@.]+\\.[^\\s@]+$");

    private final AdminRepository adminRepository;
    private final AccountEmails accountEmails;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final String adminName;
    private final String adminEmail;
    private final String adminPassword;

    public AdminInitializer(
            AdminRepository adminRepository,
            AccountEmails accountEmails,
            @Value("${admin.name:Administrador}") String adminName,
            @Value("${admin.email:}") String adminEmail,
            @Value("${admin.password:}") String adminPassword) {
        this.adminRepository = adminRepository;
        this.accountEmails = accountEmails;
        this.adminName = adminName;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    /**
     * Creates the first administrator if there is none.
     *
     * @throws IllegalStateException if ADMIN_EMAIL or ADMIN_PASSWORD break the rules, so the application stops
     */
    @PostConstruct
    public void initializeAdmin() {
        if (adminRepository.count() > 0) {
            return;
        }
        if (isBlank(adminEmail) || isBlank(adminPassword)) {
            log.warn("Não existe nenhum administrador. Para criar o primeiro, defina as variáveis de ambiente "
                    + "ADMIN_EMAIL e ADMIN_PASSWORD (pelo menos {} caracteres) e, opcionalmente, ADMIN_NAME, "
                    + "e reinicie a aplicação.", PasswordPolicy.MIN_LENGTH);
            return;
        }

        String email = AccountEmails.normalize(adminEmail);
        if (!isValidEmail(email)) {
            throw invalid("o email \"" + adminEmail.trim() + "\" não é válido");
        }
        String password;
        try {
            password = PasswordPolicy.validated(adminPassword);
            accountEmails.checkAvailable(email, AccountEmails.AccountType.ADMIN, null);
        } catch (ResponseStatusException e) {
            throw invalid(e.getReason());
        }

        String name = isBlank(adminName) ? "Administrador" : adminName.trim();
        adminRepository.save(new Admin(null, name, email, passwordEncoder.encode(password)));
        log.info("Foi criado o primeiro administrador ({}).", email);
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    /** The error that stops the application, saying which variable to fix. */
    private static IllegalStateException invalid(String reason) {
        return new IllegalStateException("Não foi possível criar o primeiro administrador a partir de ADMIN_EMAIL e "
                + "ADMIN_PASSWORD: " + reason + ". Corrija as variáveis de ambiente e reinicie a aplicação.");
    }

    /** True if the e-mail has one @, no spaces, and a domain with a dot that does not start with a dot. */
    static boolean isValidEmail(String email) {
        return EMAIL_PATTERN.matcher(email).matches();
    }
}
