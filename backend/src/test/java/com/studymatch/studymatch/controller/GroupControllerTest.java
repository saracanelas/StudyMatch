package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.RoleDistributionResponse.Member;
import com.studymatch.studymatch.dto.SavedGroupsResponse;
import com.studymatch.studymatch.dto.SavedGroupsResponse.SavedGroup;
import com.studymatch.studymatch.dto.StudentGroupResponse;
import com.studymatch.studymatch.dto.StudentGroupResponse.Colleague;
import com.studymatch.studymatch.service.GroupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GroupControllerTest {

    private static final String URL = "/api/assignments/1/groups";

    private GroupService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = Mockito.mock(GroupService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new GroupController(service))
                .setControllerAdvice(new ApiErrorHandler()).build();
    }

    private static SavedGroupsResponse savedGroups() {
        return new SavedGroupsResponse(1L, LocalDateTime.of(2026, 12, 3, 10, 0), List.of(new SavedGroup(1, 14.0,
                List.of(new Member("1", "Ana", 16.0, "Leader", 1), new Member("3", "Carla", 12.0, null, null)))));
    }

    @Test
    @DisplayName("GET returns the saved groups with the roles, and null for a member without role")
    void getGroups() throws Exception {
        when(service.getGroups(1L)).thenReturn(savedGroups());

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.groups[0].groupNumber").value(1))
                .andExpect(jsonPath("$.groups[0].members[0].role").value("Leader"))
                .andExpect(jsonPath("$.groups[0].members[1].role").doesNotExist());
    }

    @Test
    @DisplayName("POST saves the groups and returns 201")
    void saveGroups() throws Exception {
        when(service.saveGroups(1L)).thenReturn(savedGroups());

        mockMvc.perform(post(URL))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.groups[0].members[0].studentNumber").value("1"));
    }

    @Test
    @DisplayName("POST returns 409 with { error } when the groups were already saved")
    void saveGroupsConflict() throws Exception {
        when(service.saveGroups(1L)).thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Já guardados"));

        mockMvc.perform(post(URL))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Já guardados"));
    }

    @Test
    @DisplayName("DELETE returns 204")
    void deleteGroups() throws Exception {
        mockMvc.perform(delete(URL)).andExpect(status().isNoContent());

        verify(service).deleteGroups(1L);
    }

    @Test
    @DisplayName("GET of a student returns the group and the colleagues, never a role, preference or average")
    void getStudentGroup() throws Exception {
        when(service.getStudentGroup(1L, "1")).thenReturn(new StudentGroupResponse(1L, 1,
                List.of(new Colleague("1", "Ana"), new Colleague("3", "Carla"))));

        mockMvc.perform(get(URL + "/students/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.groupNumber").value(1))
                .andExpect(jsonPath("$.members[1].nameStudent").value("Carla"))
                .andExpect(jsonPath("$..role").isEmpty())
                .andExpect(jsonPath("$..preferenceRank").isEmpty())
                .andExpect(jsonPath("$..gradeAverage").isEmpty());
    }

    @Test
    @DisplayName("GET of a student returns 404 with { error } when the groups were not formed yet")
    void getStudentGroupNotFound() throws Exception {
        when(service.getStudentGroup(1L, "1"))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Ainda não formados"));

        mockMvc.perform(get(URL + "/students/1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Ainda não formados"));
    }
}
