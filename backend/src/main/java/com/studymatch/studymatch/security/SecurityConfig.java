package com.studymatch.studymatch.security;

import com.studymatch.studymatch.service.StudentService;
import com.studymatch.studymatch.service.TeacherService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;

import java.io.IOException;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity   // Enables @PreAuthorize in controllers
public class SecurityConfig {

    private static final String ADMIN = "ADMIN";
    private static final String TEACHER = "TEACHER";
    private static final String STUDENT = "STUDENT";

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, TeacherService teacherService, StudentService studentService)
            throws Exception {
        http
            // Cookie-based sessions with SameSite=Lax (see application.properties): no CSRF token
            .csrf(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)   // Logout is handled by AuthController
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((req, res, e) ->
                        writeError(res, HttpStatus.UNAUTHORIZED, "Sessão inválida ou expirada. Por favor faça login novamente."))
                .accessDeniedHandler((req, res, e) ->
                        writeError(res, HttpStatus.FORBIDDEN, "Não tem permissão para fazer essa operação")))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/error").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/logout").permitAll()

                // Grades: only the teacher of the unit can register or change them (checked with @PreAuthorize).
                // The administrator can see grades but not edit them, so this rule must come before the ADMIN one.
                .requestMatchers(HttpMethod.PUT, "/api/enrollments/*/grade").hasRole(TEACHER)

                // ADMIN only
                .requestMatchers("/api/admin/**", "/api/courses/**", "/api/enrollments/**").hasRole(ADMIN)

                // Teachers: ADMIN manages; teachers can only read their own data (checked with @PreAuthorize)
                .requestMatchers(HttpMethod.GET, "/api/teachers/*", "/api/teachers/*/units").hasAnyRole(ADMIN, TEACHER)
                .requestMatchers("/api/teachers/**").hasRole(ADMIN)

                // Course units and their students
                .requestMatchers(HttpMethod.GET, "/api/units/*/students").hasAnyRole(ADMIN, TEACHER)
                .requestMatchers("/api/units/*/students/**").hasRole(ADMIN)
                // Enrolled students with their grades: ADMIN reads all; teachers only in the units they teach
                // (checked with @PreAuthorize)
                .requestMatchers(HttpMethod.GET, "/api/units/*/enrollments").hasAnyRole(ADMIN, TEACHER)
                .requestMatchers("/api/units/*/enrollments").hasRole(ADMIN)
                // Grades from a CSV file: only the teacher of the unit (checked with @PreAuthorize)
                .requestMatchers(HttpMethod.POST, "/api/units/*/grades/import").hasRole(TEACHER)
                // Group assignments of a unit (issue #115): only the teacher of the unit creates them; the
                // administrator consults them (teachers only for the units they teach, checked with @PreAuthorize)
                .requestMatchers(HttpMethod.GET, "/api/units/*/assignments").hasAnyRole(ADMIN, TEACHER)
                .requestMatchers(HttpMethod.POST, "/api/units/*/assignments").hasRole(TEACHER)
                .requestMatchers("/api/units", "/api/units/*").hasRole(ADMIN)

                // One assignment: students too, only of their units in the assignment's year (checked with
                // @PreAuthorize); only the teacher of the unit renames or archives it
                .requestMatchers(HttpMethod.GET, "/api/assignments/*", "/api/assignments/*/roles")
                        .hasAnyRole(ADMIN, TEACHER, STUDENT)
                .requestMatchers(HttpMethod.PATCH, "/api/assignments/*").hasRole(TEACHER)
                .requestMatchers("/api/assignments/*/role-distribution").hasRole(ADMIN)
                // Cold start preview: teachers only for the units they teach (checked with @PreAuthorize)
                .requestMatchers(HttpMethod.GET, "/api/assignments/*/cold-start-distribution").hasAnyRole(ADMIN, TEACHER)

                // Group configuration of an assignment
                // (teachers only in the units they teach, checked with @PreAuthorize)
                .requestMatchers(HttpMethod.GET, "/api/assignments/*/group-configuration",
                                 "/api/assignments/*/group-configuration/preference-count").hasAnyRole(ADMIN, TEACHER)
                .requestMatchers(HttpMethod.POST, "/api/assignments/*/group-configuration").hasRole(TEACHER)
                .requestMatchers(HttpMethod.DELETE, "/api/assignments/*/group-configuration").hasAnyRole(ADMIN, TEACHER)

                // Groups of an assignment
                .requestMatchers(HttpMethod.GET, "/api/assignments/*/groups/students/*").hasRole(STUDENT)
                .requestMatchers(HttpMethod.GET, "/api/assignments/*/groups").hasAnyRole(ADMIN, TEACHER)
                .requestMatchers(HttpMethod.POST, "/api/assignments/*/groups").hasRole(TEACHER)
                .requestMatchers(HttpMethod.DELETE, "/api/assignments/*/groups").hasAnyRole(ADMIN, TEACHER)

                // Student area (also checked with @PreAuthorize: students can only access their own data)
                .requestMatchers("/api/assignments/*/role-preferences/*").hasRole(STUDENT)
                .requestMatchers("/api/students/*/assignments", "/api/students/*/quiz", "/api/students/*/grades",
                                 "/api/students/*/notifications/**").hasRole(STUDENT)

                // Student management 
                .requestMatchers("/api/students", "/api/students/*",
                                 "/api/students/*/enrollments", "/api/students/*/profile",
                                 "/api/students/*/activate", "/api/students/*/deactivate").hasRole(ADMIN)

                // All other requests are blocked until an explicit rule is added
                .anyRequest().denyAll())
            // A teacher or student deactivated while logged in loses access on their next request
            .addFilterBefore(new InactiveAccountFilter(teacherService, studentService), AuthorizationFilter.class);
        return http.build();
    }

    /**
     * Login is handled by AuthController/AuthService (BCrypt). This empty bean prevents Spring Boot
     * from creating a default "user" with a generated password.
     */
    @Bean
    UserDetailsService userDetailsService() {
        return new InMemoryUserDetailsManager();
    }

    static void writeError(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"error\":\"" + message + "\"}");   // Same { "error": ... } format as the rest of the API
    }
}
