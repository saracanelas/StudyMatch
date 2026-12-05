package com.studymatch.studymatch.security;

import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.model.Admin;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.model.UserRole;
import com.studymatch.studymatch.repository.AdminRepository;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityIntegrationTest {

    private static final AuthResult ADMIN = new AuthResult(UserRole.ADMIN, 1L, "Admin", "admin@studymatch.pt");
    private static final AuthResult TEACHER = new AuthResult(UserRole.TEACHER, 9999L, "Docente", "doc@studymatch.pt");
    private static final AuthResult STUDENT = new AuthResult(UserRole.STUDENT, 20L, "Ana", "ana@studymatch.pt", "20240001");

    @Autowired private MockMvc mockMvc;
    @Autowired private AdminRepository adminRepository;
    @Autowired private TeacherRepository teacherRepository;
    @Autowired private CurricularUnitRepository unitRepository;

    private static RequestPostProcessor as(AuthResult user) {
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.role().name()))));
    }

    //401: without permission

    static Stream<Arguments> protectedEndpoints() {
        return Stream.of(
                Arguments.of(HttpMethod.GET, "/api/courses"),
                Arguments.of(HttpMethod.POST, "/api/courses"),
                Arguments.of(HttpMethod.GET, "/api/units"),
                Arguments.of(HttpMethod.GET, "/api/students"),
                Arguments.of(HttpMethod.GET, "/api/teachers"),
                Arguments.of(HttpMethod.GET, "/api/admin"),
                Arguments.of(HttpMethod.GET, "/api/enrollments"),
                Arguments.of(HttpMethod.GET, "/api/units/1/group-configuration"),
                Arguments.of(HttpMethod.DELETE, "/api/units/1/groups"),
                Arguments.of(HttpMethod.GET, "/api/units/1/role-distribution"),
                Arguments.of(HttpMethod.GET, "/api/units/1/cold-start-distribution"),
                Arguments.of(HttpMethod.GET, "/api/students/20240001/quiz"),
                Arguments.of(HttpMethod.GET, "/api/students/20240001/notifications"),
                Arguments.of(HttpMethod.GET, "/api/units/1/role-preferences/20240001"),
                Arguments.of(HttpMethod.GET, "/api/endpoint-que-nao-existe"));
    }

    @ParameterizedTest(name = "{0} {1} sem sessão devolve 401")
    @MethodSource("protectedEndpoints")
    @DisplayName("Os endpoints protegidos devolvem 401 sem autenticação")
    void withoutAuthenticationReturns401(HttpMethod method, String url) throws Exception {
        mockMvc.perform(request(method, url))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    @DisplayName("O login continua público: um pedido inválido chega ao controller (400) em vez de 401")
    void loginIsPublic() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    //403: role without permission

    static Stream<Arguments> forbiddenForStudent() {
        return Stream.of(
                Arguments.of(HttpMethod.GET, "/api/courses"),
                Arguments.of(HttpMethod.POST, "/api/units"),
                Arguments.of(HttpMethod.GET, "/api/students"),
                Arguments.of(HttpMethod.GET, "/api/teachers"),
                Arguments.of(HttpMethod.GET, "/api/units/1/groups"),
                Arguments.of(HttpMethod.DELETE, "/api/units/1/groups"),
                Arguments.of(HttpMethod.GET, "/api/units/1/group-configuration"),
                Arguments.of(HttpMethod.GET, "/api/units/1/role-distribution"));
    }

    @ParameterizedTest(name = "estudante: {0} {1} devolve 403")
    @MethodSource("forbiddenForStudent")
    @DisplayName("Um estudante recebe 403 nos endpoints de gestão")
    void studentIsForbidden(HttpMethod method, String url) throws Exception {
        mockMvc.perform(request(method, url).with(as(STUDENT)))
                .andExpect(status().isForbidden());
    }

    static Stream<Arguments> forbiddenForTeacher() {
        return Stream.of(
                Arguments.of(HttpMethod.GET, "/api/courses"),
                Arguments.of(HttpMethod.POST, "/api/teachers"),
                Arguments.of(HttpMethod.GET, "/api/students"),
                Arguments.of(HttpMethod.DELETE, "/api/units/1/group-configuration"),
                Arguments.of(HttpMethod.DELETE, "/api/units/1/groups"),
                Arguments.of(HttpMethod.GET, "/api/students/20240001/quiz"));
    }

    @ParameterizedTest(name = "docente: {0} {1} devolve 403")
    @MethodSource("forbiddenForTeacher")
    @DisplayName("Um docente recebe 403 no que é só do admin (ou do estudante)")
    void teacherIsForbidden(HttpMethod method, String url) throws Exception {
        mockMvc.perform(request(method, url).with(as(TEACHER)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("O admin não acede à área privada do estudante")
    void adminCannotUseStudentArea() throws Exception {
        mockMvc.perform(get("/api/students/20240001/quiz").with(as(ADMIN)))
                .andExpect(status().isForbidden());
    }

    // one student can't access the other's info

    @ParameterizedTest(name = "estudante 20240001 -> {0} {1} devolve 403")
    @MethodSource("otherStudentsData")
    @DisplayName("Um estudante não consegue aceder aos dados de outro estudante")
    void studentCannotAccessAnotherStudent(HttpMethod method, String url) throws Exception {
        mockMvc.perform(request(method, url).with(as(STUDENT)))
                .andExpect(status().isForbidden());
    }

    static Stream<Arguments> otherStudentsData() {
        return Stream.of(
                Arguments.of(HttpMethod.GET, "/api/students/20240002/quiz"),
                Arguments.of(HttpMethod.GET, "/api/students/20240002/units"),
                Arguments.of(HttpMethod.GET, "/api/students/20240002/notifications"),
                Arguments.of(HttpMethod.PATCH, "/api/students/20240002/notifications/1/read"),
                Arguments.of(HttpMethod.GET, "/api/units/1/role-preferences/20240002"),
                Arguments.of(HttpMethod.GET, "/api/units/1/groups/students/20240002"));
    }

    @Test
    @DisplayName("O estudante passa a verificação nos seus próprios dados")
    void studentCanReachOwnData() throws Exception {
        mockMvc.perform(get("/api/students/20240001/quiz").with(as(STUDENT)))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
    }

    //teacher only in the uc´s they teach

    @Test
    @DisplayName("Um docente recebe 403 na configuração e nos grupos de uma UC que não leciona")
    void teacherCannotAccessUnitNotTaught() throws Exception {
        mockMvc.perform(get("/api/units/1/group-configuration").with(as(TEACHER))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/units/1/groups").with(as(TEACHER))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/units/1/groups").with(as(TEACHER))).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Pré-visualização cold start: o docente de outra UC e o estudante recebem 403; o admin e o docente da UC passam")
    void coldStartDistributionAccess() throws Exception {
        // A unit taught by a real teacher. TEACHER (id 9999) does not teach it, STUDENT is a student
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, "CS1", "Cold start"));
        Teacher teacher = new Teacher(null, "Docente Cold", "docente.cold@studymatch.pt");
        teacher.getCurricularUnits().add(unit);
        teacher = teacherRepository.save(teacher);
        AuthResult unitTeacher = new AuthResult(UserRole.TEACHER, teacher.getIdTeacher(), "Docente Cold", teacher.getEmailTeacher());
        String url = "/api/units/" + unit.getIdUnit() + "/cold-start-distribution";

        // Teacher of another unit: refused by @PreAuthorize (the response shows the quiz profiles)
        mockMvc.perform(get(url).with(as(TEACHER))).andExpect(status().isForbidden());
        // Student: refused by the SecurityConfig rule (profiles must never reach students)
        mockMvc.perform(get(url).with(as(STUDENT))).andExpect(status().isForbidden());
        // Admin and the teacher of the unit pass the security checks. The unit has no configuration, so the
        // service answers 404: what matters here is that it is neither 401 nor 403
        mockMvc.perform(get(url).with(as(ADMIN)))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
        mockMvc.perform(get(url).with(as(unitTeacher)))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
    }

    @Test
    @DisplayName("Um docente passa a verificação nas UCs que leciona")
    void teacherCanReachTaughtUnit() throws Exception {
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, "SEG1", "Segurança"));
        Teacher teacher = new Teacher(null, "Docente Seg", "docente.seg@studymatch.pt");
        teacher.getCurricularUnits().add(unit);
        teacher = teacherRepository.save(teacher);
        AuthResult realTeacher = new AuthResult(UserRole.TEACHER, teacher.getIdTeacher(), "Docente Seg", teacher.getEmailTeacher());

        mockMvc.perform(get("/api/units/" + unit.getIdUnit() + "/group-configuration").with(as(realTeacher)))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
    }

    //Login -> session -> logout

    @Test
    @DisplayName("O login cria sessão, a sessão dá acesso e o logout fecha-a")
    void loginCreatesSessionAndLogoutClosesIt() throws Exception {
        adminRepository.save(new Admin(null, "Admin Sessão", "admin.sessao@studymatch.pt",
                new BCryptPasswordEncoder().encode("Passwordteste123")));

        MvcResult login = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin.sessao@studymatch.pt\",\"password\":\"Passwordteste123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(session).isNotNull();

        mockMvc.perform(get("/api/admin").session(session)).andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/logout").session(session)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/admin").session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("O logout sem sessão aberta também responde 204")
    void logoutWithoutSession() throws Exception {
        mockMvc.perform(post("/api/auth/logout")).andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("O login com uma sessão já aberta muda o id da sessão (proteção contra session fixation)")
    void loginChangesExistingSessionId() throws Exception {
        adminRepository.save(new Admin(null, "Admin Fixation", "admin.fixation@studymatch.pt",
                new BCryptPasswordEncoder().encode("Passwordteste123")));
        MockHttpSession existingSession = new MockHttpSession();
        String idBeforeLogin = existingSession.getId();

        mockMvc.perform(post("/api/auth/login").session(existingSession).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin.fixation@studymatch.pt\",\"password\":\"Passwordteste123\"}"))
                .andExpect(status().isOk());

        assertThat(existingSession.getId()).isNotEqualTo(idBeforeLogin);
        mockMvc.perform(get("/api/admin").session(existingSession)).andExpect(status().isOk());
    }
}