package com.studymatch.studymatch.security;

import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.model.Admin;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.model.UserRole;
import com.studymatch.studymatch.repository.AdminRepository;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import com.studymatch.studymatch.service.AuthService;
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
        // TEACHER (id 9999) teaches no unit, so every request on unit 1 is refused by @PreAuthorize
        mockMvc.perform(get("/api/units/1/group-configuration").with(as(TEACHER))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/units/1/group-configuration/preference-count").with(as(TEACHER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/units/1/groups").with(as(TEACHER))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/units/1/groups").with(as(TEACHER))).andExpect(status().isForbidden());
        // Deleting is now allowed to teachers (issue #104), but only in the units they teach
        mockMvc.perform(delete("/api/units/1/group-configuration").with(as(TEACHER))).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/units/1/groups").with(as(TEACHER))).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("O docente da UC passa a verificação ao eliminar a configuração e os grupos e ao contar as preferências")
    void unitTeacherCanDeleteConfigurationAndGroups() throws Exception {
        // A new empty unit taught by this teacher, so the DELETEs never remove data of other tests
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, "DEL104", "Eliminação pelo docente"));
        Teacher teacher = new Teacher(null, "Docente Elimina", "docente.elimina104@studymatch.pt");
        teacher.getCurricularUnits().add(unit);
        teacher = teacherRepository.save(teacher);
        AuthResult unitTeacher = new AuthResult(UserRole.TEACHER, teacher.getIdTeacher(), "Docente Elimina", teacher.getEmailTeacher());
        String base = "/api/units/" + unit.getIdUnit();

        // The unit has no configuration and no groups, so the service answers 404: what matters here is that
        // the teacher of the unit passes the security checks (neither 401 nor 403)
        for (var request : List.of(delete(base + "/group-configuration"), delete(base + "/groups"),
                get(base + "/group-configuration/preference-count"))) {
            mockMvc.perform(request.with(as(unitTeacher)))
                    .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
        }
    }

    @Test
    @DisplayName("Um estudante recebe 403 ao contar as preferências da configuração")
    void studentCannotCountPreferences() throws Exception {
        // Students never manage the configuration: refused by the SecurityConfig rule
        mockMvc.perform(get("/api/units/1/group-configuration/preference-count").with(as(STUDENT)))
                .andExpect(status().isForbidden());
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

    //Creating a group configuration and forming groups: only the teacher of the unit (issue #94)

    /** A valid configuration body, so a refusal can only come from the security checks and never from validation. */
    private static final String CONFIGURATION_JSON = """
            {"numberOfStudents": 2, "roles": ["Leader", "Tester"]}""";

    @Test
    @DisplayName("O admin recebe 403 ao criar a configuração de grupos ou ao formar os grupos, mesmo numa UC com docente")
    void adminCannotCreateConfigurationOrFormGroups() throws Exception {
        // A real unit with a teacher, so the 403 is not caused by a missing unit: the admin is simply not allowed
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, "ADM94", "Sem criação pelo admin"));
        Teacher teacher = new Teacher(null, "Docente Adm", "docente.adm94@studymatch.pt");
        teacher.getCurricularUnits().add(unit);
        teacherRepository.save(teacher);
        String base = "/api/units/" + unit.getIdUnit();

        // POST group-configuration with a valid body: refused for the admin (the work belongs to the teacher)
        mockMvc.perform(post(base + "/group-configuration").with(as(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content(CONFIGURATION_JSON))
                .andExpect(status().isForbidden());
        // POST groups (form and save the groups): also refused for the admin
        mockMvc.perform(post(base + "/groups").with(as(ADMIN)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("O admin continua a consultar e a eliminar a configuração e os grupos de qualquer UC")
    void adminCanStillReadAndDeleteConfigurationAndGroups() throws Exception {
        // A new unit of its own, empty, so the DELETEs never remove data of other tests. The admin teaches nothing,
        // so GET and DELETE pass only thanks to the ADMIN role
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, "VER94", "Consulta pelo admin"));
        String base = "/api/units/" + unit.getIdUnit();

        // The unit has no configuration and no groups, so the service answers 200 (empty list of groups) or 404:
        // what matters is that none of the four is 401 or 403
        for (var request : List.of(get(base + "/group-configuration"), delete(base + "/group-configuration"),
                get(base + "/groups"), delete(base + "/groups"))) {
            mockMvc.perform(request.with(as(ADMIN)))
                    .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
        }
    }

    @Test
    @DisplayName("O docente da UC continua a poder criar a configuração e formar os grupos")
    void unitTeacherCanStillCreateConfigurationAndFormGroups() throws Exception {
        // A unit taught by this teacher, without students and without configuration
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, "DOC94", "Criação pelo docente"));
        Teacher teacher = new Teacher(null, "Docente Cria", "docente.cria94@studymatch.pt");
        teacher.getCurricularUnits().add(unit);
        teacher = teacherRepository.save(teacher);
        AuthResult unitTeacher = new AuthResult(UserRole.TEACHER, teacher.getIdTeacher(), "Docente Cria", teacher.getEmailTeacher());
        String base = "/api/units/" + unit.getIdUnit();

        // Both POSTs pass the security checks. The unit has no students and no configuration, so the service
        // answers 400 / 404 and nothing is saved: what matters here is that it is neither 401 nor 403
        mockMvc.perform(post(base + "/group-configuration").with(as(unitTeacher))
                        .contentType(MediaType.APPLICATION_JSON).content(CONFIGURATION_JSON))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
        mockMvc.perform(post(base + "/groups").with(as(unitTeacher)))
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

    //Creating administrators (issue #107)

    @Test
    @DisplayName("Um docente ou um estudante recebe 403 ao criar um administrador ou ao listá-los")
    void onlyAdminManagesAdmins() throws Exception {
        // A valid body, so a refusal can only come from the security rule on /api/admin/**
        String body = "{\"nameAdmin\":\"Intruso\",\"emailAdmin\":\"intruso107@studymatch.pt\","
                + "\"passwordAdmin\":\"Passwordteste123\"}";

        // Teacher and student: refused both when creating and when listing
        for (AuthResult user : List.of(TEACHER, STUDENT)) {
            mockMvc.perform(post("/api/admin").with(as(user)).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/admin").with(as(user))).andExpect(status().isForbidden());
        }
        // No administrator was created with that e-mail
        assertThat(adminRepository.findByEmailAdmin("intruso107@studymatch.pt")).isNull();
    }

    @Test
    @DisplayName("Um administrador criado pelo admin inicia sessão e entra como administrador")
    void createdAdminCanLogIn() throws Exception {
        // The admin creates a new administrator; the e-mail is typed with capitals and is stored in lower case
        mockMvc.perform(post("/api/admin").with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nameAdmin\":\"Nova Admin\",\"emailAdmin\":\"Nova.Admin107@StudyMatch.pt\","
                                + "\"passwordAdmin\":\"Passwordteste123\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.emailAdmin").value("nova.admin107@studymatch.pt"));

        // The new administrator logs in with the e-mail and the password chosen by the admin, and gets the ADMIN role
        MvcResult login = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nova.admin107@studymatch.pt\",\"password\":\"Passwordteste123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andReturn();

        // With that session the administration endpoints answer (the panel loads its data from them)
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        mockMvc.perform(get("/api/admin").session(session)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("O admin não consegue criar um administrador com o email de um docente (409)")
    void adminWithTeacherEmailIsRefused() throws Exception {
        // A teacher already uses this e-mail
        teacherRepository.save(new Teacher(null, "Docente 107", "docente107@studymatch.pt"));

        // Creating an administrator with it is refused, with the Portuguese message
        mockMvc.perform(post("/api/admin").with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nameAdmin\":\"Outra\",\"emailAdmin\":\"docente107@studymatch.pt\","
                                + "\"passwordAdmin\":\"Passwordteste123\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Já existe um docente com o email docente107@studymatch.pt"));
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

    // Inactive teachers (deactivated by the administrator)

    /** Saves a teacher with the given e-mail and the password "Passwordteste123". */
    private Teacher savedTeacher(String email) {
        Teacher teacher = new Teacher(null, "Docente Ativacao", email);
        teacher.setPasswordTeacher(new BCryptPasswordEncoder().encode("Passwordteste123"));
        return teacherRepository.save(teacher);
    }

    /** Logs in with the password "Passwordteste123" and returns the request result. */
    private MvcResult loginAs(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Passwordteste123\"}"))
                .andReturn();
    }

    @Test
    @DisplayName("Só o administrador pode ativar e desativar docentes")
    void onlyAdminActivatesAndDeactivatesTeachers() throws Exception {
        Teacher teacher = savedTeacher("doc.permissoes@studymatch.pt");
        String deactivate = "/api/teachers/" + teacher.getIdTeacher() + "/deactivate";
        String activate = "/api/teachers/" + teacher.getIdTeacher() + "/activate";

        // Without a session: 401; teacher (even the same one) or student: 403
        mockMvc.perform(patch(deactivate)).andExpect(status().isUnauthorized());
        mockMvc.perform(patch(deactivate).with(as(TEACHER))).andExpect(status().isForbidden());
        mockMvc.perform(patch(activate).with(as(STUDENT))).andExpect(status().isForbidden());

        // The administrator can do both
        mockMvc.perform(patch(deactivate).with(as(ADMIN)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(patch(activate).with(as(ADMIN)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
    }

    @Test
    @DisplayName("Um docente desativado não consegue iniciar sessão e volta a conseguir depois de ativado")
    void inactiveTeacherCannotLogIn() throws Exception {
        Teacher teacher = savedTeacher("doc.login@studymatch.pt");
        mockMvc.perform(patch("/api/teachers/" + teacher.getIdTeacher() + "/deactivate").with(as(ADMIN)))
                .andExpect(status().isOk());

        // Right password, but inactive: 403 with the reason and no session is created
        MvcResult refused = loginAs("doc.login@studymatch.pt");
        assertThat(refused.getResponse().getStatus()).isEqualTo(403);
        assertThat(refused.getResponse().getContentAsString()).contains("desativada");
        assertThat(refused.getRequest().getSession(false)).isNull();

        // Activated again: the login works as before
        mockMvc.perform(patch("/api/teachers/" + teacher.getIdTeacher() + "/activate").with(as(ADMIN)))
                .andExpect(status().isOk());
        assertThat(loginAs("doc.login@studymatch.pt").getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("Um docente desativado com sessão aberta perde o acesso no pedido seguinte")
    void deactivatedTeacherLosesOpenSession() throws Exception {
        Teacher teacher = savedTeacher("doc.sessao@studymatch.pt");
        String ownData = "/api/teachers/" + teacher.getIdTeacher();

        // The teacher logs in and can read their own data
        MockHttpSession session = (MockHttpSession) loginAs("doc.sessao@studymatch.pt").getRequest().getSession(false);
        assertThat(session).isNotNull();
        mockMvc.perform(get(ownData).session(session)).andExpect(status().isOk());

        // Meanwhile the administrator deactivates them
        mockMvc.perform(patch(ownData + "/deactivate").with(as(ADMIN))).andExpect(status().isOk());

        // Next request with the same session: 401 with the reason, and the session is closed
        mockMvc.perform(get(ownData).session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value(AuthService.INACTIVE_TEACHER_MESSAGE));
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    @DisplayName("Desativar tira as UCs ao docente; inativo não pode ser editado; reativado volta sem UCs")
    void deactivatedTeacherLosesUnitsAndCannotBeEdited() throws Exception {
        // Teacher who teaches one unit
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, "ATIV1", "UC do docente desativado"));
        Teacher teacher = savedTeacher("doc.ucs@studymatch.pt");
        String url = "/api/teachers/" + teacher.getIdTeacher();
        mockMvc.perform(put(url + "/units").with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                        .content("[" + unit.getIdUnit() + "]"))
                .andExpect(status().isOk());

        // Deactivated: the response already has no units
        mockMvc.perform(patch(url + "/deactivate").with(as(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.curricularUnits.length()").value(0));

        // While inactive, editing the data or the units gives 409 and changes nothing
        mockMvc.perform(put(url).with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nameTeacher\":\"Outro Nome\",\"emailTeacher\":\"doc.ucs@studymatch.pt\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Não é possível editar um docente inativo. Ative-o primeiro."));
        mockMvc.perform(put(url + "/units").with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                        .content("[" + unit.getIdUnit() + "]"))
                .andExpect(status().isConflict());
        // Still listed, as inactive, with the same name
        mockMvc.perform(get(url).with(as(ADMIN)))
                .andExpect(jsonPath("$.nameTeacher").value("Docente Ativacao"))
                .andExpect(jsonPath("$.active").value(false));

        // Activated again: no units come back
        mockMvc.perform(patch(url + "/activate").with(as(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.curricularUnits.length()").value(0));
    }
}
