package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.StudentRequest;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.service.StudentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class StudentAdminControllerTest {

    private StudentService studentService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        studentService = Mockito.mock(StudentService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new StudentAdminController(studentService))
                .setControllerAdvice(new ValidationErrorHandler())
                .build();
    }

    private static final String VALID_BODY = "{\"numberStudent\":\"2024001\",\"nameStudent\":\"Ana\","
            + "\"emailStudent\":\"ana@studymatch.pt\",\"enrollmentYear\":2024,\"birthday\":\"2004-05-01\","
            + "\"course\":{\"idCourse\":1}}";

    /** VALID_BODY without the course. */
    private static final String BODY_WITHOUT_COURSE = "{\"numberStudent\":\"2024001\",\"nameStudent\":\"Ana\","
            + "\"emailStudent\":\"ana@studymatch.pt\",\"enrollmentYear\":2024}";

    private static Student ana() {
        return new Student(1L, "2024001", "Ana", "ana@studymatch.pt", 2024);
    }

    @Test
    @DisplayName("GET /api/students returns the list of students")
    void getAll() throws Exception {
        when(studentService.getAllStudents()).thenReturn(List.of(ana()));

        mockMvc.perform(get("/api/students"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].numberStudent").value("2024001"));
    }

    @Test
    @DisplayName("GET /api/students/{id} returns the student, or 404 with { error }")
    void getById() throws Exception {
        when(studentService.getStudentById(1L)).thenReturn(ana());
        when(studentService.getStudentById(99L)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Estudante 99 não encontrado"));

        mockMvc.perform(get("/api/students/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailStudent").value("ana@studymatch.pt"));
        mockMvc.perform(get("/api/students/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Estudante 99 não encontrado"));
    }

    @Test
    @DisplayName("POST /api/students creates the student and returns 201")
    void create() throws Exception {
        when(studentService.createStudent(any(StudentRequest.class))).thenReturn(ana());

        mockMvc.perform(post("/api/students").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idStudent").value(1));
    }

    @Test
    @DisplayName("POST /api/students returns 409 with { error } when the number is taken")
    void createConflict() throws Exception {
        when(studentService.createStudent(any(StudentRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Já existe um estudante com o número 2024001"));

        mockMvc.perform(post("/api/students").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Já existe um estudante com o número 2024001"));
    }

    @Test
    @DisplayName("POST /api/students without course returns 400 with { error: \"Indique o curso do estudante\" }")
    void createWithoutCourse() throws Exception {
        // The service refuses a student without a course (see StudentServiceTest)
        when(studentService.createStudent(any(StudentRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indique o curso do estudante"));

        // The body passes the @Valid checks (the course has no @NotNull), so the service's 400 and
        // Portuguese message reach the client unchanged
        mockMvc.perform(post("/api/students").contentType(MediaType.APPLICATION_JSON).content(BODY_WITHOUT_COURSE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Indique o curso do estudante"));
    }

    @Test
    @DisplayName("POST /api/students with a course that does not exist returns 404 with { error }")
    void createWithMissingCourse() throws Exception {
        // Course 1 of VALID_BODY does not exist
        when(studentService.createStudent(any(StudentRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Curso 1 não encontrado"));

        // The service's 404 and message reach the client
        mockMvc.perform(post("/api/students").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Curso 1 não encontrado"));
    }

    @Test
    @DisplayName("PUT /api/students/{id} without course returns 400 with the Portuguese message")
    void updateWithoutCourse() throws Exception {
        // Editing student 1 without a course is refused by the service
        when(studentService.updateStudent(eq(1L), any(StudentRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indique o curso do estudante"));

        // Same 400 and message as when creating
        mockMvc.perform(put("/api/students/1").contentType(MediaType.APPLICATION_JSON).content(BODY_WITHOUT_COURSE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Indique o curso do estudante"));
    }

    @Test
    @DisplayName("POST /api/students with invalid fields returns 400 naming the fields, without calling the service")
    void createInvalid() throws Exception {
        String body = "{\"numberStudent\":\"\",\"nameStudent\":\"Ana\",\"emailStudent\":\"bad\",\"enrollmentYear\":2024}";

        mockMvc.perform(post("/api/students").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Dados inválidos nos campos: emailStudent, numberStudent"));
        verifyNoInteractions(studentService);
    }

    @Test
    @DisplayName("POST /api/students with malformed JSON returns 400 with { error }")
    void createMalformed() throws Exception {
        mockMvc.perform(post("/api/students").contentType(MediaType.APPLICATION_JSON).content("{\"enrollmentYear\":\"abc\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
        verifyNoInteractions(studentService);
    }

    @Test
    @DisplayName("PUT /api/students/{id} updates the student, or returns 404 with { error }")
    void update() throws Exception {
        when(studentService.updateStudent(eq(1L), any(StudentRequest.class))).thenReturn(ana());
        when(studentService.updateStudent(eq(99L), any(StudentRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Estudante 99 não encontrado"));

        mockMvc.perform(put("/api/students/1").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nameStudent").value("Ana"));
        mockMvc.perform(put("/api/students/99").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PATCH /api/students/{id}/deactivate returns the student marked as inactive")
    void deactivate() throws Exception {
        // The service deactivates student 1 and returns her with active = false
        Student inactive = ana();
        inactive.setActive(false);
        when(studentService.setActive(1L, false)).thenReturn(inactive);

        mockMvc.perform(patch("/api/students/1/deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idStudent").value(1))
                .andExpect(jsonPath("$.active").value(false));
        // The endpoint asked the service to deactivate (false), not to activate
        verify(studentService).setActive(1L, false);
    }

    @Test
    @DisplayName("PATCH /api/students/{id}/activate returns the student marked as active")
    void activate() throws Exception {
        when(studentService.setActive(1L, true)).thenReturn(ana());

        mockMvc.perform(patch("/api/students/1/activate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
        verify(studentService).setActive(1L, true);
    }

    @Test
    @DisplayName("PATCH deactivate / activate of an unknown student returns 404 with { error }")
    void setActiveNotFound() throws Exception {
        // There is no student 99
        when(studentService.setActive(eq(99L), anyBoolean()))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Estudante 99 não encontrado"));

        mockMvc.perform(patch("/api/students/99/deactivate"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Estudante 99 não encontrado"));
        mockMvc.perform(patch("/api/students/99/activate"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PUT /api/students/{id} of an inactive student returns 409 with { error }")
    void updateInactiveStudent() throws Exception {
        // The service refuses: student 1 is inactive
        when(studentService.updateStudent(eq(1L), any(StudentRequest.class))).thenThrow(new ResponseStatusException(
                HttpStatus.CONFLICT, "Não é possível editar um estudante inativo. Ative-o primeiro."));

        mockMvc.perform(put("/api/students/1").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Não é possível editar um estudante inativo. Ative-o primeiro."));
    }

    @Test
    @DisplayName("The list of students says whether each one is active")
    void listShowsActive() throws Exception {
        // One active and one inactive student
        Student inactive = new Student(2L, "2024002", "Rui", "rui@studymatch.pt", 2024);
        inactive.setActive(false);
        when(studentService.getAllStudents()).thenReturn(List.of(ana(), inactive));

        mockMvc.perform(get("/api/students"))
                .andExpect(jsonPath("$[0].active").value(true))
                .andExpect(jsonPath("$[1].active").value(false));
    }
}
