package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.TeacherRequest;
import com.studymatch.studymatch.dto.TeacherResponse;
import com.studymatch.studymatch.service.TeacherService;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TeacherControllerTest {

    private TeacherService teacherService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        teacherService = Mockito.mock(TeacherService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new TeacherController(teacherService))
                .setControllerAdvice(new ValidationErrorHandler())
                .build();
    }

    private static final String VALID_BODY = "{\"nameTeacher\":\"Rui Silva\",\"emailTeacher\":\"rui@studymatch.pt\"}";

    private static TeacherResponse rui() {
        return new TeacherResponse(1L, "Rui Silva", "rui@studymatch.pt");
    }

    @Test
    @DisplayName("GET /api/teachers returns the list of teachers")
    void getAll() throws Exception {
        when(teacherService.getAllTeachers()).thenReturn(List.of(rui()));

        mockMvc.perform(get("/api/teachers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].idTeacher").value(1))
                .andExpect(jsonPath("$[0].nameTeacher").value("Rui Silva"))
                .andExpect(jsonPath("$[0].emailTeacher").value("rui@studymatch.pt"));
    }

    @Test
    @DisplayName("GET /api/teachers/{id} returns the teacher, or 404 with { error }")
    void getById() throws Exception {
        when(teacherService.getTeacherById(1L)).thenReturn(rui());
        when(teacherService.getTeacherById(99L)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Docente 99 não encontrado"));

        mockMvc.perform(get("/api/teachers/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailTeacher").value("rui@studymatch.pt"));
        mockMvc.perform(get("/api/teachers/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Docente 99 não encontrado"));
    }

    @Test
    @DisplayName("POST /api/teachers creates the teacher and returns 201")
    void create() throws Exception {
        when(teacherService.createTeacher(any(TeacherRequest.class))).thenReturn(rui());

        mockMvc.perform(post("/api/teachers").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idTeacher").value(1));
    }

    @Test
    @DisplayName("POST /api/teachers returns 409 with { error } when the e-mail is taken")
    void createConflict() throws Exception {
        when(teacherService.createTeacher(any(TeacherRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Já existe um docente com o email rui@studymatch.pt"));

        mockMvc.perform(post("/api/teachers").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Já existe um docente com o email rui@studymatch.pt"));
    }

    @Test
    @DisplayName("POST /api/teachers with invalid fields returns 400 naming the fields, without calling the service")
    void createInvalid() throws Exception {
        String body = "{\"nameTeacher\":\"\",\"emailTeacher\":\"bad\"}";

        mockMvc.perform(post("/api/teachers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Dados inválidos nos campos: emailTeacher, nameTeacher"));
        verifyNoInteractions(teacherService);
    }

    @Test
    @DisplayName("POST /api/teachers with missing fields returns 400, without calling the service")
    void createMissingFields() throws Exception {
        mockMvc.perform(post("/api/teachers").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Dados inválidos nos campos: emailTeacher, nameTeacher"));
        verifyNoInteractions(teacherService);
    }

    @Test
    @DisplayName("POST /api/teachers with malformed JSON returns 400 with { error }")
    void createMalformed() throws Exception {
        mockMvc.perform(post("/api/teachers").contentType(MediaType.APPLICATION_JSON).content("not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
        verifyNoInteractions(teacherService);
    }

    @Test
    @DisplayName("PUT /api/teachers/{id} updates the teacher, or returns 404 / 409 with { error }")
    void update() throws Exception {
        when(teacherService.updateTeacher(eq(1L), any(TeacherRequest.class))).thenReturn(rui());
        when(teacherService.updateTeacher(eq(99L), any(TeacherRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Docente 99 não encontrado"));
        when(teacherService.updateTeacher(eq(2L), any(TeacherRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Já existe um docente com o email rui@studymatch.pt"));

        mockMvc.perform(put("/api/teachers/1").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nameTeacher").value("Rui Silva"));
        mockMvc.perform(put("/api/teachers/99").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Docente 99 não encontrado"));
        mockMvc.perform(put("/api/teachers/2").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("PUT /api/teachers/{id} with invalid fields returns 400, without calling the service")
    void updateInvalid() throws Exception {
        String body = "{\"nameTeacher\":\"Rui\",\"emailTeacher\":\"bad\"}";

        mockMvc.perform(put("/api/teachers/1").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Dados inválidos nos campos: emailTeacher"));
        verifyNoInteractions(teacherService);
    }
}