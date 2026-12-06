package com.studymatch.studymatch.security;

import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.service.AuthService;
import com.studymatch.studymatch.service.StudentService;
import com.studymatch.studymatch.service.TeacherService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Stops a teacher or a student who was deactivated while logged in. Login only refuses new sessions, so on every
 * request of a teacher's or student's session this filter checks in the database that the account is still active;
 * if not, it ends the session and answers 401 with { "error": message }, which sends the frontend back to the login
 * page. Administrators cannot be deactivated, so their requests are not checked.
 * Registered in {@link SecurityConfig} (not as a @Component, so it does not also run as a plain servlet filter).
 */
public class InactiveAccountFilter extends OncePerRequestFilter {

    private final TeacherService teacherService;
    private final StudentService studentService;

    /**
     * Receives the services used to check whether the teacher or student is still active.
     */
    public InactiveAccountFilter(TeacherService teacherService, StudentService studentService) {
        this.teacherService = teacherService;
        this.studentService = studentService;
    }

    /**
     * Login and logout are not checked: they must keep working for anyone, even with an old session.
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith(request.getContextPath() + "/api/auth/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String message = authentication != null && authentication.getPrincipal() instanceof AuthResult user
                ? inactiveMessage(user)
                : null;
        if (message != null) {
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            SecurityContextHolder.clearContext();
            SecurityConfig.writeError(response, HttpStatus.UNAUTHORIZED, message);
            return;
        }
        chain.doFilter(request, response);
    }

    /**
     * Returns the message for a deactivated teacher or student, or null if the user may go on.
     */
    private String inactiveMessage(AuthResult user) {
        return switch (user.role()) {
            case TEACHER -> teacherService.isDeactivated(user.id()) ? AuthService.INACTIVE_TEACHER_MESSAGE : null;
            case STUDENT -> studentService.isDeactivated(user.id()) ? AuthService.INACTIVE_STUDENT_MESSAGE : null;
            default -> null;
        };
    }
}
