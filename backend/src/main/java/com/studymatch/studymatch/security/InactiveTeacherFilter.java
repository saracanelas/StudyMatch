package com.studymatch.studymatch.security;

import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.model.UserRole;
import com.studymatch.studymatch.service.AuthService;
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
 * Stops a teacher who was deactivated while logged in. Login only refuses new sessions, so on every
 * request of a teacher's session this filter checks in the database that the teacher is still active; if not, it
 * ends the session and answers 401 with { "error": message }, which sends the frontend back to the login page.
 * Registered in {@link SecurityConfig} (not as a @Component, so it does not also run as a plain servlet filter).
 */
public class InactiveTeacherFilter extends OncePerRequestFilter {

    private final TeacherService teacherService;

    /**
     * Receives the service used to check whether the teacher is still active.
     */
    public InactiveTeacherFilter(TeacherService teacherService) {
        this.teacherService = teacherService;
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
        if (authentication != null && authentication.getPrincipal() instanceof AuthResult user
                && user.role() == UserRole.TEACHER && teacherService.isDeactivated(user.id())) {
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            SecurityContextHolder.clearContext();
            SecurityConfig.writeError(response, HttpStatus.UNAUTHORIZED, AuthService.INACTIVE_TEACHER_MESSAGE);
            return;
        }
        chain.doFilter(request, response);
    }
}
