package com.studymatch.studymatch.security;

import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.model.Admin;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Course;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentCurricularUnit;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.model.UserRole;
import com.studymatch.studymatch.repository.AdminRepository;
import com.studymatch.studymatch.repository.CourseRepository;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.GroupAssignmentRepository;
import com.studymatch.studymatch.repository.UnitEnrollmentRepository;
import com.studymatch.studymatch.model.UnitEnrollment;
import com.studymatch.studymatch.service.AcademicYears;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studymatch.studymatch.repository.TeacherRepository;
import com.studymatch.studymatch.service.AuthService;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.StudentCurricularUnitRepository;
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
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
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
    @Autowired private StudentRepository studentRepository;
    @Autowired private CourseRepository courseRepository;
    @Autowired private StudentCurricularUnitRepository enrollmentRepository;
    @Autowired private GroupAssignmentRepository assignmentRepository;
    @Autowired private UnitEnrollmentRepository unitEnrollmentRepository;
    @Autowired private ObjectMapper objectMapper;


    private static RequestPostProcessor as(AuthResult user) {
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.role().name()))));
    }

    /** A new unit, its teacher (as in the session) and an assignment "Projeto 1" of the unit in the current year. */
    private record TaughtUnit(CurricularUnit unit, AuthResult teacher, GroupAssignment assignment) {
        String unitBase() { return "/api/units/" + unit.getIdUnit(); }
        String base() { return "/api/assignments/" + assignment.getIdAssignment(); }
    }

    /**
     * Saves a unit with the given code, a teacher who teaches it and an empty assignment "Projeto 1" of the
     * current year. Each test uses its own code, so it never touches the data of the others.
     */
    private TaughtUnit taughtUnit(String code) {
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, code, "UC " + code));
        Teacher teacher = new Teacher(null, "Docente " + code, "docente." + code.toLowerCase() + "@studymatch.pt");
        teacher.getCurricularUnits().add(unit);
        teacher = teacherRepository.save(teacher);
        GroupAssignment assignment = assignmentRepository.save(
                new GroupAssignment(unit, AcademicYears.current(), "Projeto 1", teacher));
        return new TaughtUnit(unit, new AuthResult(UserRole.TEACHER, teacher.getIdTeacher(), teacher.getNameTeacher(),
                teacher.getEmailTeacher()), assignment);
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
                Arguments.of(HttpMethod.GET, "/api/units/1/assignments"),
                Arguments.of(HttpMethod.PATCH, "/api/assignments/1"),
                Arguments.of(HttpMethod.GET, "/api/assignments/1/group-configuration"),
                Arguments.of(HttpMethod.DELETE, "/api/assignments/1/groups"),
                Arguments.of(HttpMethod.GET, "/api/assignments/1/role-distribution"),
                Arguments.of(HttpMethod.GET, "/api/assignments/1/cold-start-distribution"),
                Arguments.of(HttpMethod.GET, "/api/students/20240001/quiz"),
                Arguments.of(HttpMethod.GET, "/api/students/20240001/notifications"),
                Arguments.of(HttpMethod.GET, "/api/assignments/1/role-preferences/20240001"),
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
                Arguments.of(HttpMethod.GET, "/api/units/1/assignments"),
                Arguments.of(HttpMethod.POST, "/api/units/1/assignments"),
                Arguments.of(HttpMethod.PATCH, "/api/assignments/1"),
                Arguments.of(HttpMethod.GET, "/api/assignments/1/groups"),
                Arguments.of(HttpMethod.DELETE, "/api/assignments/1/groups"),
                Arguments.of(HttpMethod.GET, "/api/assignments/1/group-configuration"),
                Arguments.of(HttpMethod.GET, "/api/assignments/1/role-distribution"));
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
                Arguments.of(HttpMethod.GET, "/api/students/20240002/assignments"),
                Arguments.of(HttpMethod.GET, "/api/students/20240002/notifications"),
                Arguments.of(HttpMethod.PATCH, "/api/students/20240002/notifications/1/read"),
                Arguments.of(HttpMethod.GET, "/api/assignments/1/role-preferences/20240002"),
                Arguments.of(HttpMethod.GET, "/api/assignments/1/groups/students/20240002"));
    }

    @Test
    @DisplayName("O estudante passa a verificação nos seus próprios dados")
    void studentCanReachOwnData() throws Exception {
        mockMvc.perform(get("/api/students/20240001/quiz").with(as(STUDENT)))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
    }

    //teacher only in the uc´s they teach

    @Test
    @DisplayName("Um docente recebe 403 na configuração e nos grupos de um trabalho de uma UC que não leciona")
    void teacherCannotAccessUnitNotTaught() throws Exception {
        // A real assignment of a unit with its own teacher; TEACHER (id 9999) teaches no unit
        String base = taughtUnit("NAO115").base();

        // Every request on the assignment is refused by @PreAuthorize
        mockMvc.perform(get(base + "/group-configuration").with(as(TEACHER))).andExpect(status().isForbidden());
        mockMvc.perform(get(base + "/group-configuration/preference-count").with(as(TEACHER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(base + "/groups").with(as(TEACHER))).andExpect(status().isForbidden());
        mockMvc.perform(post(base + "/groups").with(as(TEACHER))).andExpect(status().isForbidden());
        // Deleting is allowed to teachers (issue #104), but only in the units they teach
        mockMvc.perform(delete(base + "/group-configuration").with(as(TEACHER))).andExpect(status().isForbidden());
        mockMvc.perform(delete(base + "/groups").with(as(TEACHER))).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("O docente da UC passa a verificação ao eliminar a configuração e os grupos e ao contar as preferências")
    void unitTeacherCanDeleteConfigurationAndGroups() throws Exception {
        // A new empty assignment of a unit taught by this teacher, so the DELETEs never remove data of other tests
        TaughtUnit taught = taughtUnit("DEL104");
        String base = taught.base();

        // The assignment has no configuration and no groups, so the service answers 404: what matters here is
        // that the teacher of the unit passes the security checks (neither 401 nor 403)
        for (var request : List.of(delete(base + "/group-configuration"), delete(base + "/groups"),
                get(base + "/group-configuration/preference-count"))) {
            mockMvc.perform(request.with(as(taught.teacher())))
                    .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
        }
    }

    @Test
    @DisplayName("Um estudante recebe 403 ao contar as preferências da configuração")
    void studentCannotCountPreferences() throws Exception {
        // Students never manage the configuration: refused by the SecurityConfig rule
        mockMvc.perform(get("/api/assignments/1/group-configuration/preference-count").with(as(STUDENT)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Pré-visualização cold start: o docente de outra UC e o estudante recebem 403; o admin e o docente da UC passam")
    void coldStartDistributionAccess() throws Exception {
        // An assignment of a unit taught by a real teacher. TEACHER (id 9999) does not teach it, STUDENT is a student
        TaughtUnit taught = taughtUnit("CS1");
        String url = taught.base() + "/cold-start-distribution";

        // Teacher of another unit: refused by @PreAuthorize (the response shows the quiz profiles)
        mockMvc.perform(get(url).with(as(TEACHER))).andExpect(status().isForbidden());
        // Student: refused by the SecurityConfig rule (profiles must never reach students)
        mockMvc.perform(get(url).with(as(STUDENT))).andExpect(status().isForbidden());
        // Admin and the teacher of the unit pass the security checks. The assignment has no configuration, so the
        // service answers 404: what matters here is that it is neither 401 nor 403
        mockMvc.perform(get(url).with(as(ADMIN)))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
        mockMvc.perform(get(url).with(as(taught.teacher())))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
    }

    //Creating a group configuration and forming groups: only the teacher of the unit (issue #94)

    /** A valid configuration body, so a refusal can only come from the security checks and never from validation. */
    private static final String CONFIGURATION_JSON = """
            {"numberOfStudents": 2, "roles": ["Leader", "Tester"]}""";

    @Test
    @DisplayName("O admin recebe 403 ao criar a configuração de grupos ou ao formar os grupos, mesmo numa UC com docente")
    void adminCannotCreateConfigurationOrFormGroups() throws Exception {
        // A real assignment of a unit with a teacher, so the 403 is not caused by a missing one: the admin is simply
        // not allowed
        String base = taughtUnit("ADM94").base();

        // POST group-configuration with a valid body: refused for the admin (the work belongs to the teacher)
        mockMvc.perform(post(base + "/group-configuration").with(as(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content(CONFIGURATION_JSON))
                .andExpect(status().isForbidden());
        // POST groups (form and save the groups): also refused for the admin
        mockMvc.perform(post(base + "/groups").with(as(ADMIN)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("O admin continua a consultar e a eliminar a configuração e os grupos de qualquer trabalho")
    void adminCanStillReadAndDeleteConfigurationAndGroups() throws Exception {
        // A new assignment of its own, empty, so the DELETEs never remove data of other tests. The admin teaches
        // nothing, so GET and DELETE pass only thanks to the ADMIN role
        String base = taughtUnit("VER94").base();

        // The assignment has no configuration and no groups, so the service answers 200 (empty list of groups) or
        // 404: what matters is that none of the four is 401 or 403
        for (var request : List.of(get(base + "/group-configuration"), delete(base + "/group-configuration"),
                get(base + "/groups"), delete(base + "/groups"))) {
            mockMvc.perform(request.with(as(ADMIN)))
                    .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
        }
    }

    @Test
    @DisplayName("O docente da UC continua a poder criar a configuração e formar os grupos")
    void unitTeacherCanStillCreateConfigurationAndFormGroups() throws Exception {
        // An assignment of a unit taught by this teacher, without students and without configuration
        TaughtUnit taught = taughtUnit("DOC94");
        String base = taught.base();

        // Both POSTs pass the security checks. The unit has no students and no configuration, so the service
        // answers 400 / 404 and nothing is saved: what matters here is that it is neither 401 nor 403
        mockMvc.perform(post(base + "/group-configuration").with(as(taught.teacher()))
                        .contentType(MediaType.APPLICATION_JSON).content(CONFIGURATION_JSON))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
        mockMvc.perform(post(base + "/groups").with(as(taught.teacher())))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
    }

    @Test
    @DisplayName("Um docente passa a verificação nos trabalhos das UCs que leciona")
    void teacherCanReachTaughtUnit() throws Exception {
        // The teacher of SEG1 asks for the configuration of its assignment
        TaughtUnit taught = taughtUnit("SEG1");

        // There is no configuration yet (404), but the security checks let the request through
        mockMvc.perform(get(taught.base() + "/group-configuration").with(as(taught.teacher())))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
    }

    // Group assignments per unit and academic year (issue #115)

    /** Saves a student with a grade average and enrolls them in the unit in the given academic year. */
    private AuthResult enrolledStudent(CurricularUnit unit, String number, double average, String year) {
        Student student = new Student(null, number, "Aluno " + number, number + "@studymatch.pt", 2024);
        student.setGradeAverage(average);
        student = studentRepository.save(student);
        unitEnrollmentRepository.save(new UnitEnrollment(unit, number, year));
        return new AuthResult(UserRole.STUDENT, student.getIdStudent(), student.getNameStudent(),
                student.getEmailStudent(), number);
    }

    /** Reads the JSON body of a response. */
    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    /** Creates an assignment through the API, as the teacher, and returns its id. */
    private long createAssignment(TaughtUnit taught, String name) throws Exception {
        MvcResult created = mockMvc.perform(post(taught.unitBase() + "/assignments").with(as(taught.teacher()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return json(created).get("idAssignment").asLong();
    }

    @Test
    @DisplayName("Um docente de outra UC recebe 403 ao listar, criar, consultar ou alterar trabalhos")
    void teacherOfAnotherUnitCannotManageAssignments() throws Exception {
        // AS115 has its own teacher; TEACHER (id 9999) teaches no unit
        TaughtUnit taught = taughtUnit("AS115");

        // Listing and creating in the unit, reading and renaming/archiving the assignment: all refused
        mockMvc.perform(get(taught.unitBase() + "/assignments").with(as(TEACHER))).andExpect(status().isForbidden());
        mockMvc.perform(post(taught.unitBase() + "/assignments").with(as(TEACHER))
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Intruso\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(taught.base()).with(as(TEACHER))).andExpect(status().isForbidden());
        mockMvc.perform(patch(taught.base()).with(as(TEACHER))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"ARCHIVED\"}"))
                .andExpect(status().isForbidden());
        // The admin consults but never creates: the assignments belong to the teacher
        mockMvc.perform(get(taught.unitBase() + "/assignments").with(as(ADMIN))).andExpect(status().isOk());
        mockMvc.perform(post(taught.unitBase() + "/assignments").with(as(ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Do admin\"}"))
                .andExpect(status().isForbidden());
        // Nothing was created or archived: the unit still has only "Projeto 1", open
        assertThat(assignmentRepository.findByCurricularUnitIdUnitOrderByAcademicYearDescCreatedAtAscIdAssignmentAsc(
                taught.unit().getIdUnit())).extracting(GroupAssignment::getName).containsExactly("Projeto 1");
    }

    @Test
    @DisplayName("\"Projeto 1\" (grupos de 4) e \"Projeto 2\" (grupos de 2) na mesma UC e ano dão grupos diferentes ao estudante")
    void twoProjectsInTheSameYear() throws Exception {
        // PR115 has 4 students this year; its "Projeto 1" comes from taughtUnit, "Projeto 2" is created by the teacher
        TaughtUnit taught = taughtUnit("PR115");
        String year = AcademicYears.current();
        AuthResult ana = enrolledStudent(taught.unit(), "1150001", 16, year);
        for (String number : List.of("1150002", "1150003", "1150004")) {
            enrolledStudent(taught.unit(), number, 12, year);
        }
        long projeto1 = taught.assignment().getIdAssignment();
        long projeto2 = createAssignment(taught, "Projeto 2");

        // Groups of 4 in "Projeto 1" and of 2 in "Projeto 2", both by roles
        mockMvc.perform(post("/api/assignments/" + projeto1 + "/group-configuration").with(as(taught.teacher()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"numberOfStudents\": 4, \"roles\": [\"A\", \"B\", \"C\", \"D\"]}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/assignments/" + projeto2 + "/group-configuration").with(as(taught.teacher()))
                        .contentType(MediaType.APPLICATION_JSON).content(CONFIGURATION_JSON))
                .andExpect(status().isCreated());

        // Ana sees both assignments, to rank her roles in each
        JsonNode assignments = json(mockMvc.perform(get("/api/students/1150001/assignments").with(as(ana)))
                .andExpect(status().isOk()).andReturn());
        assertThat(assignments.findValuesAsText("name")).containsExactly("Projeto 1", "Projeto 2");

        // The teacher forms the groups of both
        mockMvc.perform(post("/api/assignments/" + projeto1 + "/groups").with(as(taught.teacher())))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/assignments/" + projeto2 + "/groups").with(as(taught.teacher())))
                .andExpect(status().isCreated());

        // Ana has a different group in each project: the four students in "Projeto 1", two in "Projeto 2"
        JsonNode group1 = json(mockMvc.perform(get("/api/assignments/" + projeto1 + "/groups/students/1150001")
                .with(as(ana))).andExpect(status().isOk()).andReturn());
        JsonNode group2 = json(mockMvc.perform(get("/api/assignments/" + projeto2 + "/groups/students/1150001")
                .with(as(ana))).andExpect(status().isOk()).andReturn());
        assertThat(group1.get("members")).hasSize(4);
        assertThat(group2.get("members")).hasSize(2);
        // Both assignments now have their groups formed, each with its own number of groups
        JsonNode list = json(mockMvc.perform(get(taught.unitBase() + "/assignments").with(as(taught.teacher())))
                .andExpect(status().isOk()).andReturn());
        assertThat(list.findValuesAsText("status")).containsExactly("GROUPS_FORMED", "GROUPS_FORMED");
        assertThat(list.findValues("numberOfGroups")).extracting(JsonNode::asLong).containsExactly(1L, 2L);
    }

    @Test
    @DisplayName("Um trabalho arquivado sai da lista do ano, aparece em \"Arquivados\" e só pode ser consultado")
    void archivedAssignmentIsReadOnly() throws Exception {
        // ARC115 has "Projeto 1" this year
        TaughtUnit taught = taughtUnit("ARC115");

        // The teacher archives it
        mockMvc.perform(patch(taught.base()).with(as(taught.teacher()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"ARCHIVED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"));

        // It leaves the list of the year and appears only when the archived ones are asked for
        mockMvc.perform(get(taught.unitBase() + "/assignments").with(as(taught.teacher())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get(taught.unitBase() + "/assignments?includeArchived=true").with(as(taught.teacher())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Projeto 1"))
                .andExpect(jsonPath("$[0].status").value("ARCHIVED"));
        // Read only: no configuration, no rename (409); reading the groups still works
        mockMvc.perform(post(taught.base() + "/group-configuration").with(as(taught.teacher()))
                        .contentType(MediaType.APPLICATION_JSON).content(CONFIGURATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("está arquivado")));
        mockMvc.perform(patch(taught.base()).with(as(taught.teacher()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Outro nome\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(get(taught.base() + "/groups").with(as(taught.teacher()))).andExpect(status().isOk());
    }

    @Test
    @DisplayName("No ano seguinte cria-se um novo trabalho e o do ano anterior aparece em \"Arquivados\"")
    void lastYearAssignmentIsArchived() throws Exception {
        // YR115 had "Projeto 1" last year, never archived by hand
        TaughtUnit taught = taughtUnit("YR115");
        String lastYear = AcademicYears.previous(AcademicYears.current());
        GroupAssignment old = assignmentRepository.save(
                new GroupAssignment(taught.unit(), lastYear, "Projeto Antigo", null));

        // This year's list shows only this year's "Projeto 1"; the old one is in the archived ones, as ARCHIVED
        mockMvc.perform(get(taught.unitBase() + "/assignments").with(as(taught.teacher())))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].academicYear").value(AcademicYears.current()));
        mockMvc.perform(get("/api/assignments/" + old.getIdAssignment()).with(as(taught.teacher())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"))
                .andExpect(jsonPath("$.academicYear").value(lastYear));
        // Last year's assignment can no longer be configured
        mockMvc.perform(post("/api/assignments/" + old.getIdAssignment() + "/group-configuration")
                        .with(as(taught.teacher())).contentType(MediaType.APPLICATION_JSON).content(CONFIGURATION_JSON))
                .andExpect(status().isConflict());
        // A new assignment with the old name is created in the current year
        long renewed = createAssignment(taught, "Projeto Antigo");
        mockMvc.perform(get("/api/assignments/" + renewed).with(as(taught.teacher())))
                .andExpect(jsonPath("$.academicYear").value(AcademicYears.current()))
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    @DisplayName("Um estudante só vê os trabalhos das UCs em que está inscrito nesse ano")
    void studentSeesOnlyTheirYear() throws Exception {
        // ST115 has "Projeto 1" this year, configured; Rui took the unit last year only, Sara takes it this year
        TaughtUnit taught = taughtUnit("ST115");
        AuthResult rui = enrolledStudent(taught.unit(), "1150011", 14, AcademicYears.previous(AcademicYears.current()));
        AuthResult sara = enrolledStudent(taught.unit(), "1150012", 14, AcademicYears.current());
        enrolledStudent(taught.unit(), "1150013", 14, AcademicYears.current());
        mockMvc.perform(post(taught.base() + "/group-configuration").with(as(taught.teacher()))
                        .contentType(MediaType.APPLICATION_JSON).content(CONFIGURATION_JSON))
                .andExpect(status().isCreated());

        // Rui does not see this year's assignment, and cannot open it nor its roles
        mockMvc.perform(get("/api/students/1150011/assignments").with(as(rui)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get(taught.base()).with(as(rui))).andExpect(status().isForbidden());
        mockMvc.perform(get(taught.base() + "/roles").with(as(rui))).andExpect(status().isForbidden());
        // Sara sees it and can open it
        mockMvc.perform(get("/api/students/1150012/assignments").with(as(sara)))
                .andExpect(jsonPath("$[0].name").value("Projeto 1"));
        mockMvc.perform(get(taught.base()).with(as(sara))).andExpect(status().isOk());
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

    // Editing and deleting administrators (issue #112)

    /** Saves an administrator with the password "Passwordteste123" and returns them as they are in the session. */
    private AuthResult savedAdmin(String name, String email) {
        Admin admin = adminRepository.save(new Admin(null, name, email,
                new BCryptPasswordEncoder().encode("Passwordteste123")));
        return new AuthResult(UserRole.ADMIN, admin.getIdAdmin(), name, email);
    }

    /** Status of a login with the given e-mail and password. */
    private int loginStatus(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andReturn().getResponse().getStatus();
    }

    @Test
    @DisplayName("Um docente ou estudante recebe 403 ao editar e ao eliminar administradores")
    void onlyAdminEditsAndDeletesAdmins() throws Exception {
        AuthResult target = savedAdmin("Alvo 112", "alvo112@studymatch.pt");
        // A valid body, so a refusal can only come from the security rule on /api/admin/**
        String body = "{\"nameAdmin\":\"Mudado\",\"emailAdmin\":\"mudado112@studymatch.pt\"}";

        // Teacher and student: refused on both endpoints
        for (AuthResult user : List.of(TEACHER, STUDENT)) {
            mockMvc.perform(put("/api/admin/" + target.id()).with(as(user))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete("/api/admin/" + target.id()).with(as(user)))
                    .andExpect(status().isForbidden());
        }
        // The administrator is still there, unchanged
        assertThat(adminRepository.findById(target.id())).get()
                .extracting(Admin::getEmailAdmin).isEqualTo("alvo112@studymatch.pt");
    }

    @Test
    @DisplayName("O admin edita outro administrador, que passa a entrar com o email e a palavra-passe novos")
    void editedAdminLogsInWithNewData() throws Exception {
        AuthResult editor = savedAdmin("Editor 112", "editor112@studymatch.pt");
        AuthResult edited = savedAdmin("Editado 112", "editado112@studymatch.pt");

        // The editor changes the name, the e-mail (typed with capitals) and the password of the other admin
        mockMvc.perform(put("/api/admin/" + edited.id()).with(as(editor)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nameAdmin\":\"Editado Novo\",\"emailAdmin\":\"Novo.Editado112@StudyMatch.pt\","
                                + "\"passwordAdmin\":\"NovaPassword456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nameAdmin").value("Editado Novo"))
                .andExpect(jsonPath("$.emailAdmin").value("novo.editado112@studymatch.pt"));

        // The old e-mail and the old password no longer work; the new ones do
        assertThat(loginStatus("editado112@studymatch.pt", "Passwordteste123")).isEqualTo(401);
        assertThat(loginStatus("novo.editado112@studymatch.pt", "Passwordteste123")).isEqualTo(401);
        assertThat(loginStatus("novo.editado112@studymatch.pt", "NovaPassword456")).isEqualTo(200);
    }

    @Test
    @DisplayName("Editar um administrador sem palavra-passe mantém a atual")
    void editingWithoutPasswordKeepsIt() throws Exception {
        AuthResult editor = savedAdmin("Editor 112b", "editor112b@studymatch.pt");
        AuthResult edited = savedAdmin("Editado 112b", "editado112b@studymatch.pt");

        // Only the name changes; the body has no password
        mockMvc.perform(put("/api/admin/" + edited.id()).with(as(editor)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nameAdmin\":\"Outro Nome\",\"emailAdmin\":\"editado112b@studymatch.pt\"}"))
                .andExpect(status().isOk());

        // The admin still logs in with the old password
        assertThat(loginStatus("editado112b@studymatch.pt", "Passwordteste123")).isEqualTo(200);
    }

    @Test
    @DisplayName("Mudar o email de um administrador para o de um docente devolve 409")
    void editedAdminWithTeacherEmailIsRefused() throws Exception {
        AuthResult editor = savedAdmin("Editor 112c", "editor112c@studymatch.pt");
        AuthResult edited = savedAdmin("Editado 112c", "editado112c@studymatch.pt");
        // A teacher already uses this e-mail
        teacherRepository.save(new Teacher(null, "Docente 112", "docente112@studymatch.pt"));

        mockMvc.perform(put("/api/admin/" + edited.id()).with(as(editor)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nameAdmin\":\"Editado\",\"emailAdmin\":\"docente112@studymatch.pt\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Já existe um docente com o email docente112@studymatch.pt"));

        // The administrator keeps the old e-mail
        assertThat(adminRepository.findById(edited.id())).get()
                .extracting(Admin::getEmailAdmin).isEqualTo("editado112c@studymatch.pt");
    }

    @Test
    @DisplayName("Um admin que edita os próprios dados continua com sessão, já com o nome e o email novos")
    void editingOwnDataUpdatesSession() throws Exception {
        AuthResult self = savedAdmin("Própria 112", "propria112@studymatch.pt");
        // A real login, so the session is the one the browser would have
        MvcResult login = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"propria112@studymatch.pt\",\"password\":\"Passwordteste123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        // The admin changes their own name and e-mail
        mockMvc.perform(put("/api/admin/" + self.id()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nameAdmin\":\"Própria Nova\",\"emailAdmin\":\"propria.nova112@studymatch.pt\"}"))
                .andExpect(status().isOk());

        // The session now has the new data, the same id and still the ADMIN role
        SecurityContext context = (SecurityContext) session.getAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertThat(context.getAuthentication().getPrincipal()).isEqualTo(
                new AuthResult(UserRole.ADMIN, self.id(), "Própria Nova", "propria.nova112@studymatch.pt"));
        // And it keeps working: the panel loads without logging in again
        mockMvc.perform(get("/api/admin").session(session)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("O admin elimina outro administrador, que deixa de conseguir iniciar sessão")
    void deletedAdminCannotLogIn() throws Exception {
        AuthResult deleter = savedAdmin("Quem Elimina 112", "elimina112@studymatch.pt");
        AuthResult deleted = savedAdmin("Eliminado 112", "eliminado112@studymatch.pt");
        // Before: the admin to delete logs in
        assertThat(loginStatus("eliminado112@studymatch.pt", "Passwordteste123")).isEqualTo(200);

        mockMvc.perform(delete("/api/admin/" + deleted.id()).with(as(deleter)))
                .andExpect(status().isNoContent());

        // After: the account is gone and the login is refused
        assertThat(adminRepository.findById(deleted.id())).isEmpty();
        assertThat(loginStatus("eliminado112@studymatch.pt", "Passwordteste123")).isEqualTo(401);
    }

    @Test
    @DisplayName("Um admin não pode eliminar a própria conta (409)")
    void adminCannotDeleteOwnAccount() throws Exception {
        AuthResult self = savedAdmin("Própria Conta 112", "propriaconta112@studymatch.pt");
        // Another admin exists, so the refusal is not because of the last-admin rule
        savedAdmin("Outro 112", "outro112@studymatch.pt");

        mockMvc.perform(delete("/api/admin/" + self.id()).with(as(self)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error")
                        .value("Não pode eliminar a sua própria conta. Tem de ser outro administrador a fazê-lo"));

        // The account is still there
        assertThat(adminRepository.findById(self.id())).isPresent();
    }

    @Test
    @Transactional // rolled back at the end, so the other tests keep their administrators
    @DisplayName("Não é possível eliminar o último administrador (409)")
    void lastAdminCannotBeDeleted() throws Exception {
        // Only one administrator is left in the database
        adminRepository.deleteAll();
        AuthResult last = savedAdmin("Último 112", "ultimo112@studymatch.pt");
        // A session of an admin that was already deleted (not the same account, so only the last-admin rule applies)
        AuthResult formerAdmin = new AuthResult(UserRole.ADMIN, last.id() + 1000, "Antigo", "antigo112@studymatch.pt");

        mockMvc.perform(delete("/api/admin/" + last.id()).with(as(formerAdmin)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Não é possível eliminar o último administrador"));

        // The platform keeps its administrator
        assertThat(adminRepository.count()).isEqualTo(1);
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
        // No session cookie at all: logging out is not an error, there is just nothing to end
        mockMvc.perform(post("/api/auth/logout")).andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("O login com uma sessão já aberta muda o id da sessão (proteção contra session fixation)")
    void loginChangesExistingSessionId() throws Exception {
        // An admin who logs in from a browser that already has a session (e.g. one planted by an attacker)
        adminRepository.save(new Admin(null, "Admin Fixation", "admin.fixation@studymatch.pt",
                new BCryptPasswordEncoder().encode("Passwordteste123")));
        MockHttpSession existingSession = new MockHttpSession();
        String idBeforeLogin = existingSession.getId();

        mockMvc.perform(post("/api/auth/login").session(existingSession).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin.fixation@studymatch.pt\",\"password\":\"Passwordteste123\"}"))
                .andExpect(status().isOk());

        // The login gave the session a new id, so the old (known) id is useless, and the session is logged in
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

    @Test
    @DisplayName("O admin vê as notas mas recebe 403 ao alterá-las")
    void adminReadsGradesButCannotEditThem() throws Exception {
        // A student enrolled, without a grade, in a unit with no teacher
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, "NOTA1", "Notas só de leitura"));
        Student student = studentRepository.save(new Student(null, "NOTA001", "Aluno Notas", "aluno.notas1@studymatch.pt", 2024));
        StudentCurricularUnit enrollment = enrollmentRepository.save(new StudentCurricularUnit(student, unit));

        // The admin can read the enrollments (with the grades) of the unit
        mockMvc.perform(get("/api/units/" + unit.getIdUnit() + "/enrollments").with(as(ADMIN)))
                .andExpect(status().isOk());
        // ...but only the teacher of the unit registers grades: the admin gets 403
        mockMvc.perform(put("/api/enrollments/" + enrollment.getIdEnrollment() + "/grade").with(as(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"grade\":15}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Minhas UCs: o estudante vê as suas notas; outro estudante, o docente e o admin recebem 403")
    void studentSeesOwnGradesOnly() throws Exception {
        // Student MINHA001 has a 17 in unit MINHA1
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, "MINHA1", "Minhas UCs"));
        Student student = studentRepository.save(new Student(null, "MINHA001", "Aluna Minhas", "aluna.minhas1@studymatch.pt", 2024));
        StudentCurricularUnit enrollment = new StudentCurricularUnit(student, unit);
        enrollment.setCuGrade(17.0);
        enrollmentRepository.save(enrollment);
        AuthResult owner = new AuthResult(UserRole.STUDENT, student.getIdStudent(), "Aluna Minhas", student.getEmailStudent(), "MINHA001");

        // The student reads their own unit and grade
        mockMvc.perform(get("/api/students/MINHA001/grades").with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.units[0].codeUnit").value("MINHA1"))
                .andExpect(jsonPath("$.units[0].grade").value(17.0));

        // Another student (20240001), a teacher and the admin cannot read these grades
        mockMvc.perform(get("/api/students/MINHA001/grades").with(as(STUDENT))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/students/MINHA001/grades").with(as(TEACHER))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/students/MINHA001/grades").with(as(ADMIN))).andExpect(status().isForbidden());
        // Without a session: 401
        mockMvc.perform(get("/api/students/MINHA001/grades")).andExpect(status().isUnauthorized());
    }

    // Teacher grades only in the units they teach; reads enrollments only of those units

    /** Saves a teacher who teaches the given unit and returns them as the logged-in user. */
    private AuthResult teacherOf(CurricularUnit unit, String name, String email) {
        Teacher teacher = new Teacher(null, name, email);
        teacher.getCurricularUnits().add(unit);
        teacher = teacherRepository.save(teacher);
        return new AuthResult(UserRole.TEACHER, teacher.getIdTeacher(), name, email);
    }

    /** Saves a student enrolled in the given unit, without grade. */
    private StudentCurricularUnit enrolledStudent(CurricularUnit unit, String number, String email) {
        Student student = studentRepository.save(new Student(null, number, "Aluno " + number, email, 2024));
        return enrollmentRepository.save(new StudentCurricularUnit(student, unit));
    }

    @Test
    @DisplayName("O docente da UC consegue alterar a nota de uma inscrição (200)")
    void unitTeacherCanGradeEnrollment() throws Exception {
        // The teacher of NOTA2 and a student enrolled in NOTA2 without a grade
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, "NOTA2", "Notas pelo docente"));
        AuthResult unitTeacher = teacherOf(unit, "Docente Notas", "docente.notas2@studymatch.pt");
        StudentCurricularUnit enrollment = enrolledStudent(unit, "NOTA002", "aluno.notas2@studymatch.pt");

        // 200 with the new grade, and the response does not expose the student's personal data
        mockMvc.perform(put("/api/enrollments/" + enrollment.getIdEnrollment() + "/grade").with(as(unitTeacher))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"grade\":15}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cuGrade").value(15.0))
                .andExpect(jsonPath("$.student").doesNotExist())
                .andExpect(jsonPath("$.emailStudent").doesNotExist());

        // The grade was really saved
        assertThat(enrollmentRepository.findById(enrollment.getIdEnrollment()).orElseThrow().getCuGrade())
                .isEqualTo(15.0);
    }

    @Test
    @DisplayName("Um docente que não leciona a UC recebe 403 ao alterar a nota, e a nota não muda")
    void teacherOfAnotherUnitCannotGradeEnrollment() throws Exception {
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, "NOTA3", "Notas de outra UC"));
        CurricularUnit otherUnit = unitRepository.save(new CurricularUnit(null, "NOTA3B", "Outra UC"));
        // A real teacher, but of another unit: the 403 comes from the unit, not from the teacher not existing
        AuthResult otherTeacher = teacherOf(otherUnit, "Docente Outra UC", "docente.outra3@studymatch.pt");
        StudentCurricularUnit enrollment = enrolledStudent(unit, "NOTA003", "aluno.notas3@studymatch.pt");
        String url = "/api/enrollments/" + enrollment.getIdEnrollment() + "/grade";

        mockMvc.perform(put(url).with(as(otherTeacher))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"grade\":15}"))
                .andExpect(status().isForbidden());
        // A teacher without any unit (id 9999) is refused too
        mockMvc.perform(put(url).with(as(TEACHER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"grade\":15}"))
                .andExpect(status().isForbidden());

        // The enrollment still has no grade
        assertThat(enrollmentRepository.findById(enrollment.getIdEnrollment()).orElseThrow().getCuGrade()).isNull();
    }

    @Test
    @DisplayName("Um docente que não leciona a UC recebe 403 ao listar as inscrições; o docente da UC recebe 200")
    void teacherOfAnotherUnitCannotListEnrollments() throws Exception {
        // NOTA4 has its teacher and one student; another teacher teaches only NOTA4B
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, "NOTA4", "Inscrições da UC"));
        CurricularUnit otherUnit = unitRepository.save(new CurricularUnit(null, "NOTA4B", "Outra UC"));
        AuthResult unitTeacher = teacherOf(unit, "Docente Inscrições", "docente.insc4@studymatch.pt");
        AuthResult otherTeacher = teacherOf(otherUnit, "Docente Outra UC 4", "docente.outra4@studymatch.pt");
        enrolledStudent(unit, "NOTA004", "aluno.notas4@studymatch.pt");
        String url = "/api/units/" + unit.getIdUnit() + "/enrollments";

        // The teacher of another unit and a teacher without units get 403
        mockMvc.perform(get(url).with(as(otherTeacher))).andExpect(status().isForbidden());
        mockMvc.perform(get(url).with(as(TEACHER))).andExpect(status().isForbidden());
        // Control: the teacher of the unit does get the list, so the 403 above is really about the unit;
        // the list has the name and number only, not the student's personal data
        mockMvc.perform(get(url).with(as(unitTeacher)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nameStudent").value("Aluno NOTA004"))
                .andExpect(jsonPath("$[0].numberStudent").value("NOTA004"))
                .andExpect(jsonPath("$[0].student").doesNotExist())
                .andExpect(jsonPath("$[0].emailStudent").doesNotExist())
                .andExpect(jsonPath("$[0].birthday").doesNotExist())
                .andExpect(jsonPath("$[0].gradeAverage").doesNotExist());
    }

    // Inactive students (deactivated by the administrator)

    /** Saves a student with the given number and e-mail and the password "Passwordteste123". */
    private Student savedStudent(String number, String email) {
        Student student = new Student(null, number, "Aluno Ativacao", email, 2024);
        student.setPasswordStudent(new BCryptPasswordEncoder().encode("Passwordteste123"));
        return studentRepository.save(student);
    }

    @Test
    @DisplayName("Só o administrador pode ativar e desativar estudantes")
    void onlyAdminActivatesAndDeactivatesStudents() throws Exception {
        Student student = savedStudent("ATIVA001", "aluno.permissoes@studymatch.pt");
        String deactivate = "/api/students/" + student.getIdStudent() + "/deactivate";
        String activate = "/api/students/" + student.getIdStudent() + "/activate";

        // Without a session: 401; teacher or student: 403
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
    @DisplayName("Um estudante desativado não consegue iniciar sessão e volta a conseguir depois de ativado")
    void inactiveStudentCannotLogIn() throws Exception {
        Student student = savedStudent("ATIVA002", "aluno.login@studymatch.pt");
        mockMvc.perform(patch("/api/students/" + student.getIdStudent() + "/deactivate").with(as(ADMIN)))
                .andExpect(status().isOk());

        // Right password, but inactive: 403 with the reason and no session is created
        MvcResult refused = loginAs("aluno.login@studymatch.pt");
        assertThat(refused.getResponse().getStatus()).isEqualTo(403);
        assertThat(refused.getResponse().getContentAsString()).contains("desativada");
        assertThat(refused.getRequest().getSession(false)).isNull();

        // Activated again: the login works as before
        mockMvc.perform(patch("/api/students/" + student.getIdStudent() + "/activate").with(as(ADMIN)))
                .andExpect(status().isOk());
        assertThat(loginAs("aluno.login@studymatch.pt").getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("Um estudante desativado com sessão aberta perde o acesso no pedido seguinte")
    void deactivatedStudentLosesOpenSession() throws Exception {
        Student student = savedStudent("ATIVA003", "aluno.sessao@studymatch.pt");
        String ownNotifications = "/api/students/ATIVA003/notifications";

        // The student logs in and can read their own notifications
        MockHttpSession session = (MockHttpSession) loginAs("aluno.sessao@studymatch.pt").getRequest().getSession(false);
        assertThat(session).isNotNull();
        mockMvc.perform(get(ownNotifications).session(session)).andExpect(status().isOk());

        // Meanwhile the administrator deactivates them
        mockMvc.perform(patch("/api/students/" + student.getIdStudent() + "/deactivate").with(as(ADMIN)))
                .andExpect(status().isOk());

        // Next request with the same session: 401 with the reason, and the session is closed
        mockMvc.perform(get(ownNotifications).session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value(AuthService.INACTIVE_STUDENT_MESSAGE));
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    @DisplayName("Um estudante inativo não pode ser editado (409) até ser ativado")
    void inactiveStudentCannotBeEdited() throws Exception {
        Course course = courseRepository.save(new Course(null, "ATIV", "Curso Ativacao"));
        Student student = savedStudent("ATIVA004", "aluno.editar@studymatch.pt");
        String url = "/api/students/" + student.getIdStudent();
        String body = "{\"numberStudent\":\"ATIVA004\",\"nameStudent\":\"Outro Nome\","
                + "\"emailStudent\":\"aluno.editar@studymatch.pt\",\"enrollmentYear\":2024,"
                + "\"course\":{\"idCourse\":" + course.getIdCourse() + "}}";
        mockMvc.perform(patch(url + "/deactivate").with(as(ADMIN))).andExpect(status().isOk());

        // While inactive: 409 and the name stays the same
        mockMvc.perform(put(url).with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Não é possível editar um estudante inativo. Ative-o primeiro."));
        mockMvc.perform(get(url).with(as(ADMIN)))
                .andExpect(jsonPath("$.nameStudent").value("Aluno Ativacao"))
                .andExpect(jsonPath("$.active").value(false));

        // Activated again: it can be edited
        mockMvc.perform(patch(url + "/activate").with(as(ADMIN))).andExpect(status().isOk());
        mockMvc.perform(put(url).with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nameStudent").value("Outro Nome"));
    }

    @Test
    @DisplayName("Desativar tira o estudante das UCs mas mantém as notas; reativado não volta às UCs sozinho")
    void deactivatedStudentLeavesUnitsButKeepsGrades() throws Exception {
        // Student associated with a unit, with a grade in that unit
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, "ATIV2", "UC do estudante desativado"));
        Student student = savedStudent("ATIVA005", "aluno.ucs@studymatch.pt");
        String students = "/api/units/" + unit.getIdUnit() + "/students";
        mockMvc.perform(post(students).with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentNumber\":\"ATIVA005\"}"))
                .andExpect(status().isCreated());
        StudentCurricularUnit graded = new StudentCurricularUnit(student, unit);
        graded.setCuGrade(16.0);
        enrollmentRepository.save(graded);

        mockMvc.perform(patch("/api/students/" + student.getIdStudent() + "/deactivate").with(as(ADMIN)))
                .andExpect(status().isOk());

        // No longer in the unit: it moved to the removed students of the unit
        mockMvc.perform(get(students).with(as(ADMIN)))
                .andExpect(jsonPath("$[?(@ == 'ATIVA005')]").isEmpty());
        mockMvc.perform(get(students + "/inactive").with(as(ADMIN)))
                .andExpect(jsonPath("$[?(@ == 'ATIVA005')]").isNotEmpty());
        // The history stays: the grade is still there
        assertThat(enrollmentRepository.findByStudent_IdStudent(student.getIdStudent()))
                .extracting(StudentCurricularUnit::getCuGrade).containsExactly(16.0);

        // While inactive, the student cannot be associated with the unit again
        mockMvc.perform(post(students + "/ATIVA005/reactivate").with(as(ADMIN)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("O aluno ATIVA005 está desativado. Ative-o primeiro."));

        // Activated again: still out of the unit, until the administrator reactivates them there
        mockMvc.perform(patch("/api/students/" + student.getIdStudent() + "/activate").with(as(ADMIN)))
                .andExpect(status().isOk());
        mockMvc.perform(get(students).with(as(ADMIN)))
                .andExpect(jsonPath("$[?(@ == 'ATIVA005')]").isEmpty());
        mockMvc.perform(post(students + "/ATIVA005/reactivate").with(as(ADMIN)))
                .andExpect(status().isOk());
        mockMvc.perform(get(students).with(as(ADMIN)))
                .andExpect(jsonPath("$[?(@ == 'ATIVA005')]").isNotEmpty());
    }

    @Test
    @DisplayName("O histórico de um estudante inativo fica guardado mas não é visível; volta a aparecer quando é reativado")
    void inactiveStudentHistoryIsHiddenUntilReactivated() throws Exception {
        // A unit with its teacher and a student enrolled in it with grade 14
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, "ATIV3", "UC do histórico escondido"));
        AuthResult unitTeacher = teacherOf(unit, "Docente Historico", "docente.historico@studymatch.pt");
        StudentCurricularUnit enrollment = enrolledStudent(unit, "ATIVA006", "aluno.historico@studymatch.pt");
        enrollment.setCuGrade(14.0);
        enrollmentRepository.save(enrollment);
        Long idStudent = enrollment.getStudent().getIdStudent();
        String unitEnrollments = "/api/units/" + unit.getIdUnit() + "/enrollments";
        String grade = "/api/enrollments/" + enrollment.getIdEnrollment() + "/grade";

        mockMvc.perform(patch("/api/students/" + idStudent + "/deactivate").with(as(ADMIN))).andExpect(status().isOk());

        // The teacher of the unit no longer sees the student in "Alunos e notas"
        mockMvc.perform(get(unitEnrollments).with(as(unitTeacher)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        // Changing the grade gives 409 and the grade stays 14
        mockMvc.perform(put(grade).with(as(unitTeacher)).contentType(MediaType.APPLICATION_JSON).content("{\"grade\":18}"))
                .andExpect(status().isConflict());
        assertThat(enrollmentRepository.findById(enrollment.getIdEnrollment()).orElseThrow().getCuGrade()).isEqualTo(14.0);
        // The administrator does not receive the enrollments either: per unit, in the full list and per student
        mockMvc.perform(get(unitEnrollments).with(as(ADMIN))).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/enrollments").with(as(ADMIN)))
                .andExpect(jsonPath("$[?(@.idEnrollment == " + enrollment.getIdEnrollment() + ")]").isEmpty());
        mockMvc.perform(get("/api/students/" + idStudent + "/enrollments").with(as(ADMIN)))
                .andExpect(jsonPath("$.length()").value(0));

        // Reactivated: everything is visible again, with the same grade, and the teacher can grade again
        mockMvc.perform(patch("/api/students/" + idStudent + "/activate").with(as(ADMIN))).andExpect(status().isOk());
        mockMvc.perform(get(unitEnrollments).with(as(unitTeacher)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].numberStudent").value("ATIVA006"))
                .andExpect(jsonPath("$[0].cuGrade").value(14.0));
        mockMvc.perform(get("/api/enrollments").with(as(ADMIN)))
                .andExpect(jsonPath("$[?(@.idEnrollment == " + enrollment.getIdEnrollment() + ")]").isNotEmpty());
        mockMvc.perform(get("/api/students/" + idStudent + "/enrollments").with(as(ADMIN)))
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(put(grade).with(as(unitTeacher)).contentType(MediaType.APPLICATION_JSON).content("{\"grade\":18}"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Um estudante inativo com a palavra-passe errada recebe a resposta normal, sem saber que está desativado")
    void inactiveStudentWithWrongPasswordGetsTheUsualAnswer() throws Exception {
        Student student = savedStudent("ATIVA007", "aluno.errada@studymatch.pt");
        mockMvc.perform(patch("/api/students/" + student.getIdStudent() + "/deactivate").with(as(ADMIN)))
                .andExpect(status().isOk());

        // Wrong password: the usual 401, with no word about the account being deactivated
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"aluno.errada@studymatch.pt\",\"password\":\"PalavraErrada1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Email ou palavra-passe incorretos"));
    }

    @Test
    @DisplayName("O admin não recebe a média nem o perfil de um estudante inativo; voltam quando é reativado")
    void inactiveStudentAverageAndProfileAreHidden() throws Exception {
        // A student with average 16, then deactivated
        Student student = savedStudent("ATIVA008", "aluno.media@studymatch.pt");
        student.setGradeAverage(16.0);
        student = studentRepository.save(student);
        String inList = "$[?(@.numberStudent == 'ATIVA008')].gradeAverage";
        String profile = "/api/students/" + student.getIdStudent() + "/profile";
        mockMvc.perform(patch("/api/students/" + student.getIdStudent() + "/deactivate").with(as(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gradeAverage").value(org.hamcrest.Matchers.nullValue()));

        // In the list of students the average comes as null, and the profile is refused with 409
        mockMvc.perform(get("/api/students").with(as(ADMIN)))
                .andExpect(jsonPath(inList).value(org.hamcrest.Matchers.contains(org.hamcrest.Matchers.nullValue())));
        mockMvc.perform(get(profile).with(as(ADMIN))).andExpect(status().isConflict());
        // The average is still saved
        assertThat(studentRepository.findById(student.getIdStudent()).orElseThrow().getGradeAverage()).isEqualTo(16.0);

        // Reactivated: the average and the profile are visible again
        mockMvc.perform(patch("/api/students/" + student.getIdStudent() + "/activate").with(as(ADMIN)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/students").with(as(ADMIN))).andExpect(jsonPath(inList).value(16.0));
        mockMvc.perform(get(profile).with(as(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gradeAverage").value(16.0));
    }

    @Test
    @DisplayName("POST /api/students/import: só o admin; com uma linha inválida devolve 400 e não cria ninguém")
    void importStudentsIsAdminOnlyAndAllOrNothing() throws Exception {
        // One student whose course (999999) does not exist, so the only row of the file is invalid
        String body = """
                {"password":"Password123","students":[
                  {"line":2,"student":{"numberStudent":"IMPT01","nameStudent":"Ana Import",
                    "emailStudent":"impt01@studymatch.pt","enrollmentYear":2024,"course":{"idCourse":999999}}}]}
                """;
        long before = studentRepository.count();

        // Teachers and students cannot import students
        mockMvc.perform(post("/api/students/import").with(as(TEACHER))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/students/import").with(as(STUDENT))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());

        // The admin can, but the invalid row gives 400 with its line number (2: the header is line 1)
        mockMvc.perform(post("/api/students/import").with(as(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].line").value(2))
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("Nenhum estudante foi criado")));

        // Nothing was created
        assertThat(studentRepository.count()).isEqualTo(before);
    }
    @Test
    @DisplayName("Importar notas por CSV: só o docente da UC; tudo ou nada; conta a melhor nota do estudante")
    void importGradesIsTeacherOnlyAllOrNothingAndBestGradeCounts() throws Exception {
        // NOTA5 has its teacher; NOTA005 failed it last year with 8 and is enrolled again this year;
        // NOTA006 is enrolled this year only
        CurricularUnit unit = unitRepository.save(new CurricularUnit(null, "NOTA5", "Notas por CSV"));
        CurricularUnit otherUnit = unitRepository.save(new CurricularUnit(null, "NOTA5B", "Outra UC"));
        AuthResult unitTeacher = teacherOf(unit, "Docente CSV", "docente.csv5@studymatch.pt");
        AuthResult otherTeacher = teacherOf(otherUnit, "Docente Outra UC 5", "docente.outra5@studymatch.pt");
        StudentCurricularUnit retake = enrolledStudent(unit, "NOTA005", "aluno.notas5@studymatch.pt");
        StudentCurricularUnit failed = new StudentCurricularUnit(retake.getStudent(), unit,
                AcademicYears.previous(AcademicYears.current()));
        failed.setCuGrade(8.0);
        enrollmentRepository.save(failed);
        StudentCurricularUnit other = enrolledStudent(unit, "NOTA006", "aluno.notas6@studymatch.pt");
        String url = "/api/units/" + unit.getIdUnit() + "/grades/import";
        String valid = "{\"grades\":[{\"line\":2,\"numberStudent\":\"NOTA005\",\"grade\":14},"
                + "{\"line\":3,\"numberStudent\":\"NOTA006\",\"grade\":11.5}]}";

        // The admin, a student, the teacher of another unit and a teacher without units get 403
        for (AuthResult user : List.of(ADMIN, STUDENT, otherTeacher, TEACHER)) {
            mockMvc.perform(post(url).with(as(user)).contentType(MediaType.APPLICATION_JSON).content(valid))
                    .andExpect(status().isForbidden());
        }

        // A file with one invalid line (a student not enrolled in NOTA5) is refused as a whole: 400, line 3
        String oneInvalid = "{\"grades\":[{\"line\":2,\"numberStudent\":\"NOTA005\",\"grade\":14},"
                + "{\"line\":3,\"numberStudent\":\"NAOEXISTE\",\"grade\":12}]}";
        mockMvc.perform(post(url).with(as(unitTeacher)).contentType(MediaType.APPLICATION_JSON).content(oneInvalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].line").value(3));
        // ...and NOTA005's valid line was not saved either
        assertThat(enrollmentRepository.findById(retake.getIdEnrollment()).orElseThrow().getCuGrade()).isNull();

        // The valid file: 200 with both grades, saved in this year's enrollments
        mockMvc.perform(post(url).with(as(unitTeacher)).contentType(MediaType.APPLICATION_JSON).content(valid))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(2));
        assertThat(enrollmentRepository.findById(retake.getIdEnrollment()).orElseThrow().getCuGrade()).isEqualTo(14.0);
        assertThat(enrollmentRepository.findById(other.getIdEnrollment()).orElseThrow().getCuGrade()).isEqualTo(11.5);
        // Last year's 8 is kept, but the average counts NOTA5 once, with the best grade (14)
        assertThat(enrollmentRepository.findById(failed.getIdEnrollment()).orElseThrow().getCuGrade()).isEqualTo(8.0);
        assertThat(studentRepository.findByNumberStudent("NOTA005").getGradeAverage()).isEqualTo(14.0);

        // In "Minhas UCs" the student sees NOTA5 once, with 14 and this year
        Student student = retake.getStudent();
        AuthResult owner = new AuthResult(UserRole.STUDENT, student.getIdStudent(), student.getNameStudent(),
                student.getEmailStudent(), "NOTA005");
        mockMvc.perform(get("/api/students/NOTA005/grades").with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gradeAverage").value(14.0))
                .andExpect(jsonPath("$.units.length()").value(1))
                .andExpect(jsonPath("$.units[0].grade").value(14.0))
                .andExpect(jsonPath("$.units[0].academicYear").value(AcademicYears.current()));
    }
    @Test
    @DisplayName("POST /api/students/import: com todas as linhas válidas cria os estudantes, que entram com a palavra-passe comum")
    void importStudentsCreatesThemWithTheSharedPassword() throws Exception {
        // A course and two valid students of that course
        Long courseId = courseRepository.save(new Course(null, "IMPC", "Curso Importação")).getIdCourse();
        String body = """
                {"password":"Password123","students":[
                  {"line":2,"student":{"numberStudent":"IMPT02","nameStudent":"Rita Import",
                    "emailStudent":"impt02@studymatch.pt","enrollmentYear":2024,"course":{"idCourse":%d}}},
                  {"line":3,"student":{"numberStudent":"IMPT03","nameStudent":"Rui Import",
                    "emailStudent":"impt03@studymatch.pt","enrollmentYear":2025,"course":{"idCourse":%d}}}]}
                """.formatted(courseId, courseId);

        // 201 with the number of students created
        mockMvc.perform(post("/api/students/import").with(as(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.created").value(2));

        // Both exist, and the first one logs in with the shared password
        assertThat(studentRepository.findByNumberStudent("IMPT02")).isNotNull();
        assertThat(studentRepository.findByNumberStudent("IMPT03")).isNotNull();
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"impt02@studymatch.pt\",\"password\":\"Password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentNumber").value("IMPT02"));
    }
}
