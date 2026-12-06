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
import com.studymatch.studymatch.dto.CurricularUnitResponse;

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
    @DisplayName("POST /api/teachers passes name, e-mail and unitIds to the service in a single request")
    void createWithUnitIds() throws Exception {
        when(teacherService.createTeacher(any(TeacherRequest.class))).thenReturn(rui());

        mockMvc.perform(post("/api/teachers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nameTeacher\":\"Rui Silva\",\"emailTeacher\":\"rui@studymatch.pt\",\"unitIds\":[1,2]}"))
                .andExpect(status().isCreated());

        verify(teacherService).createTeacher(new TeacherRequest("Rui Silva", "rui@studymatch.pt", List.of(1L, 2L)));
    }

    @Test
    @DisplayName("POST /api/teachers returns 400 with { error } when unitIds has an invalid id")
    void createInvalidUnitId() throws Exception {
        when(teacherService.createTeacher(any(TeacherRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "A lista de UCs contém um id inválido"));

        mockMvc.perform(post("/api/teachers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nameTeacher\":\"Rui Silva\",\"emailTeacher\":\"rui@studymatch.pt\",\"unitIds\":[1,null]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("A lista de UCs contém um id inválido"));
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
    @DisplayName("PUT /api/teachers/{id} passes name, e-mail and unitIds to the service in a single request")
    void updateWithUnitIds() throws Exception {
        when(teacherService.updateTeacher(eq(1L), any(TeacherRequest.class))).thenReturn(rui());

        mockMvc.perform(put("/api/teachers/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nameTeacher\":\"Rui Silva\",\"emailTeacher\":\"rui@studymatch.pt\",\"unitIds\":[1,2]}"))
                .andExpect(status().isOk());

        verify(teacherService).updateTeacher(1L, new TeacherRequest("Rui Silva", "rui@studymatch.pt", List.of(1L, 2L)));
    }

    @Test
    @DisplayName("PUT /api/teachers/{id} without unitIds sends null so the units are kept")
    void updateWithoutUnitIds() throws Exception {
        when(teacherService.updateTeacher(eq(1L), any(TeacherRequest.class))).thenReturn(rui());

        mockMvc.perform(put("/api/teachers/1").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk());

        verify(teacherService).updateTeacher(1L, new TeacherRequest("Rui Silva", "rui@studymatch.pt", null));
    }

    @Test
    @DisplayName("PUT /api/teachers/{id} returns 404 with { error } when a unit in unitIds does not exist")
    void updateUnknownUnit() throws Exception {
        when(teacherService.updateTeacher(eq(1L), any(TeacherRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Uma ou mais UCs indicadas não existem"));

        mockMvc.perform(put("/api/teachers/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nameTeacher\":\"Rui Silva\",\"emailTeacher\":\"rui@studymatch.pt\",\"unitIds\":[99]}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Uma ou mais UCs indicadas não existem"));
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

        // ---- GET /api/teachers/{id}/units ----

    @Test
    @DisplayName("GET /api/teachers/{id}/units returns the units of the teacher, or 404 with { error }")
    void getUnits() throws Exception {
        when(teacherService.getTeacherUnits(1L)).thenReturn(List.of(new CurricularUnitResponse(5L, "SQ", "Software Quality")));
        when(teacherService.getTeacherUnits(99L)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Docente 99 não encontrado"));

        mockMvc.perform(get("/api/teachers/1/units"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].idUnit").value(5))
                .andExpect(jsonPath("$[0].codeUnit").value("SQ"));
        mockMvc.perform(get("/api/teachers/99/units"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Docente 99 não encontrado"));
    }

    @Test
    @DisplayName("Teacher responses include the units with the field names the frontend reads")
    void teacherResponseIncludesUnits() throws Exception {
        when(teacherService.getTeacherById(1L)).thenReturn(new TeacherResponse(1L, "Rui Silva", "rui@studymatch.pt",
                List.of(new CurricularUnitResponse(5L, "SQ", "Software Quality"))));

        mockMvc.perform(get("/api/teachers/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.curricularUnits[0].idUnit").value(5))
                .andExpect(jsonPath("$.curricularUnits[0].nameUnit").value("Software Quality"));
    }

    // ---- PUT /api/teachers/{id}/units ----

    @Test
    @DisplayName("PUT /api/teachers/{id}/units passes the list of ids to the service and returns 200")
    void setUnits() throws Exception {
        when(teacherService.setTeacherUnits(1L, List.of(1L, 2L))).thenReturn(rui());

        mockMvc.perform(put("/api/teachers/1/units").contentType(MediaType.APPLICATION_JSON).content("[1,2]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idTeacher").value(1));
        verify(teacherService).setTeacherUnits(1L, List.of(1L, 2L));
    }

    @Test
    @DisplayName("PUT /api/teachers/{id}/units accepts an empty list")
    void setUnitsEmptyList() throws Exception {
        when(teacherService.setTeacherUnits(1L, List.of())).thenReturn(rui());

        mockMvc.perform(put("/api/teachers/1/units").contentType(MediaType.APPLICATION_JSON).content("[]"))
                .andExpect(status().isOk());
        verify(teacherService).setTeacherUnits(1L, List.of());
    }

    @Test
    @DisplayName("PUT /api/teachers/{id}/units returns 404 / 400 with { error } when the service refuses the list")
    void setUnitsErrors() throws Exception {
        when(teacherService.setTeacherUnits(eq(99L), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Docente 99 não encontrado"));
        when(teacherService.setTeacherUnits(eq(1L), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Uma ou mais UCs indicadas não existem"));

        mockMvc.perform(put("/api/teachers/99/units").contentType(MediaType.APPLICATION_JSON).content("[1]"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Docente 99 não encontrado"));
        mockMvc.perform(put("/api/teachers/1/units").contentType(MediaType.APPLICATION_JSON).content("[7]"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Uma ou mais UCs indicadas não existem"));
    }

    @Test
    @DisplayName("PUT /api/teachers/{id}/units with a malformed body returns 400 with { error }, without calling the service")
    void setUnitsMalformed() throws Exception {
        mockMvc.perform(put("/api/teachers/1/units").contentType(MediaType.APPLICATION_JSON).content("[\"abc\"]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
        mockMvc.perform(put("/api/teachers/1/units").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(teacherService);
    }

    @Test
    @DisplayName("PATCH /api/teachers/{id}/deactivate returns the teacher marked as inactive")
    void deactivate() throws Exception {
        // The service deactivates teacher 1 and returns him with active = false
        when(teacherService.setActive(1L, false))
                .thenReturn(new TeacherResponse(1L, "Rui Silva", "rui@studymatch.pt", List.of(), false));

        mockMvc.perform(patch("/api/teachers/1/deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idTeacher").value(1))
                .andExpect(jsonPath("$.active").value(false));
        // The endpoint asked the service to deactivate (false), not to activate
        verify(teacherService).setActive(1L, false);
    }

    @Test
    @DisplayName("PATCH /api/teachers/{id}/activate returns the teacher marked as active")
    void activate() throws Exception {
        when(teacherService.setActive(1L, true)).thenReturn(rui());

        mockMvc.perform(patch("/api/teachers/1/activate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
        verify(teacherService).setActive(1L, true);
    }

    @Test
    @DisplayName("PATCH deactivate / activate of an unknown teacher returns 404 with { error }")
    void setActiveNotFound() throws Exception {
        // There is no teacher 99
        when(teacherService.setActive(eq(99L), anyBoolean()))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Docente 99 não encontrado"));

        mockMvc.perform(patch("/api/teachers/99/deactivate"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Docente 99 não encontrado"));
        mockMvc.perform(patch("/api/teachers/99/activate"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("The list of teachers says whether each one is active")
    void listShowsActive() throws Exception {
        // One active and one inactive teacher
        when(teacherService.getAllTeachers()).thenReturn(List.of(rui(),
                new TeacherResponse(2L, "Ana Costa", "ana@studymatch.pt", List.of(), false)));

        mockMvc.perform(get("/api/teachers"))
                .andExpect(jsonPath("$[0].active").value(true))
                .andExpect(jsonPath("$[1].active").value(false));
    }

    @Test
    @DisplayName("PUT /api/teachers/{id} of an inactive teacher returns 409 with { error }")
    void updateInactiveTeacher() throws Exception {
        // The service refuses: teacher 1 is inactive
        when(teacherService.updateTeacher(eq(1L), any(TeacherRequest.class))).thenThrow(new ResponseStatusException(
                HttpStatus.CONFLICT, "Não é possível editar um docente inativo. Ative-o primeiro."));

        mockMvc.perform(put("/api/teachers/1").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Não é possível editar um docente inativo. Ative-o primeiro."));
    }
}
