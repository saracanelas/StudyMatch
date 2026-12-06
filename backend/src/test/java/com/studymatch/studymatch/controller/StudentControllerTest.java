package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.GroupAssignmentResponse;
import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.GroupFormationMode;
import com.studymatch.studymatch.model.Notification;
import com.studymatch.studymatch.service.GroupAssignmentService;
import com.studymatch.studymatch.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class StudentControllerTest {

    private GroupAssignmentService assignmentService;
    private NotificationService notificationService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        assignmentService = Mockito.mock(GroupAssignmentService.class);
        notificationService = Mockito.mock(NotificationService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new StudentController(assignmentService, notificationService))
                .setControllerAdvice(new ApiErrorHandler()).build();
    }

    /** "Projeto 1" of SQ this year, configured by roles, still without groups. */
    private static GroupAssignmentResponse projeto1() {
        return new GroupAssignmentResponse(3L, 1L, "SQ", "Software Quality", "2026/27", "Projeto 1",
                AssignmentStatus.OPEN, null, "Rui", GroupFormationMode.ROLES, 4, 0);
    }

    @Test
    @DisplayName("GET /assignments returns the assignments of the student, with their unit")
    void getAssignments() throws Exception {
        // Without a mode the service is asked for every assignment (cold start included)
        when(assignmentService.getStudentAssignments("12345", null)).thenReturn(List.of(projeto1()));

        // The page shows the assignment and its unit
        mockMvc.perform(get("/api/students/12345/assignments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idAssignment").value(3))
                .andExpect(jsonPath("$[0].name").value("Projeto 1"))
                .andExpect(jsonPath("$[0].codeUnit").value("SQ"));
    }

    @Test
    @DisplayName("GET /assignments?mode=ROLES passes the mode to the service")
    void getAssignmentsWithRoles() throws Exception {
        // The service answers with the assignments of the given mode; here only "Projeto 1" uses roles
        when(assignmentService.getStudentAssignments("12345", GroupFormationMode.ROLES)).thenReturn(List.of(projeto1()));

        // The query parameter reaches the service as the enum value
        mockMvc.perform(get("/api/students/12345/assignments").param("mode", "ROLES"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].mode").value("ROLES"));
    }

    @Test
    @DisplayName("GET /notifications returns the notifications without the nested unit")
    void getNotifications() throws Exception {
        Notification notification = new Notification("12345", new CurricularUnit(1L, "SQ", "Software Quality"), "Olá");
        when(notificationService.getNotifications("12345")).thenReturn(List.of(notification));

        mockMvc.perform(get("/api/students/12345/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].message").value("Olá"))
                .andExpect(jsonPath("$[0].idUnit").value(1))
                .andExpect(jsonPath("$[0].read").value(false))
                .andExpect(jsonPath("$[0].curricularUnit").doesNotExist());
    }

    @Test
    @DisplayName("PATCH /notifications/{id}/read returns 404 with { error } for an unknown notification")
    void markAsReadNotFound() throws Exception {
        when(notificationService.markAsRead("12345", 7L))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Notificação 7 não encontrada"));

        mockMvc.perform(patch("/api/students/12345/notifications/7/read"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Notificação 7 não encontrada"));
    }
}
