package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.dto.GroupAssignmentRequest;
import com.studymatch.studymatch.dto.GroupAssignmentResponse;
import com.studymatch.studymatch.dto.GroupAssignmentUpdateRequest;
import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.UserRole;
import com.studymatch.studymatch.service.GroupAssignmentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Tests of {@link GroupAssignmentController} (issue #115) without security, with the service mocked.
 */
class GroupAssignmentControllerTest {

    private GroupAssignmentService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = Mockito.mock(GroupAssignmentService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new GroupAssignmentController(service))
                .setControllerAdvice(new ApiErrorHandler()).build();
    }

    /** "Projeto 1" of SQ in 2026/27, with the given status. */
    private static GroupAssignmentResponse projeto1(AssignmentStatus status) {
        return new GroupAssignmentResponse(5L, 1L, "SQ", "Software Quality", "2026/27", "Projeto 1", status,
                null, "Rui", null, null, 0);
    }

    @Test
    @DisplayName("GET lists the assignments of the unit, without the archived ones unless asked for")
    void list() throws Exception {
        when(service.getAssignments(1L, false)).thenReturn(List.of(projeto1(AssignmentStatus.OPEN)));
        when(service.getAssignments(1L, true)).thenReturn(List.of());

        // By default the archived ones are left out
        mockMvc.perform(get("/api/units/1/assignments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Projeto 1"))
                .andExpect(jsonPath("$[0].academicYear").value("2026/27"));
        // includeArchived=true is passed to the service
        mockMvc.perform(get("/api/units/1/assignments?includeArchived=true")).andExpect(status().isOk());
        verify(service).getAssignments(1L, true);
    }

    @Test
    @DisplayName("POST creates the assignment with the id of the teacher in session and answers 201")
    void create() throws Exception {
        when(service.createAssignment(eq(1L), any(), any())).thenReturn(projeto1(AssignmentStatus.OPEN));
        // Teacher 7 is logged in
        var teacher = UsernamePasswordAuthenticationToken.authenticated(
                new AuthResult(UserRole.TEACHER, 7L, "Rui", "rui@studymatch.pt"), null, List.of());

        mockMvc.perform(post("/api/units/1/assignments").principal(teacher)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Projeto 1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"));

        // The service records teacher 7 as the creator
        verify(service).createAssignment(1L, new GroupAssignmentRequest("Projeto 1"), 7L);
    }

    @Test
    @DisplayName("POST returns 400 with the message when the name is missing or too long")
    void createInvalidName() throws Exception {
        // A blank name
        mockMvc.perform(post("/api/units/1/assignments")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("O nome do trabalho é obrigatório"));
        // 61 characters, one more than allowed
        mockMvc.perform(post("/api/units/1/assignments")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"" + "a".repeat(61) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("O nome do trabalho pode ter no máximo 60 caracteres"));
        // The service is never called
        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("PATCH archives the assignment, and refuses a blank new name with 400")
    void update() throws Exception {
        when(service.updateAssignment(eq(5L), any())).thenReturn(projeto1(AssignmentStatus.ARCHIVED));

        // Archiving goes to the service as it was sent
        mockMvc.perform(patch("/api/assignments/5")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"ARCHIVED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"));
        verify(service).updateAssignment(5L, new GroupAssignmentUpdateRequest(null, AssignmentStatus.ARCHIVED));

        // A name with only spaces is refused before reaching the service
        mockMvc.perform(patch("/api/assignments/5")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("O nome do trabalho não pode ficar vazio"));
        verify(service, times(1)).updateAssignment(any(), any());
    }

    @Test
    @DisplayName("The errors of the service reach the client as {error}")
    void serviceErrors() throws Exception {
        // The assignment is archived: the service answers 409
        when(service.updateAssignment(eq(5L), any())).thenThrow(new ResponseStatusException(HttpStatus.CONFLICT,
                "O trabalho \"Projeto 1\" (2026/27) está arquivado e só pode ser consultado"));
        when(service.getAssignment(9L)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Trabalho 9 não encontrado"));

        mockMvc.perform(patch("/api/assignments/5")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Outro\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("O trabalho \"Projeto 1\" (2026/27) está arquivado e só pode ser consultado"));
        // An unknown assignment: 404 with the message
        mockMvc.perform(get("/api/assignments/9"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Trabalho 9 não encontrado"));
    }
}
