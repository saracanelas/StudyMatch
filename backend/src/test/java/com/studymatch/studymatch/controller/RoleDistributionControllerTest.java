package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.RoleDistributionResponse;
import com.studymatch.studymatch.dto.RoleDistributionResponse.GroupSummary;
import com.studymatch.studymatch.dto.RoleDistributionResponse.Member;
import com.studymatch.studymatch.dto.RoleDistributionResponse.RoleSummary;
import com.studymatch.studymatch.service.RoleDistributionService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RoleDistributionControllerTest {

    private static final String URL = "/api/assignments/1/role-distribution";

    private RoleDistributionService service;
    private MockMvc mockMvc;

    /**
     * Runs before each test: a mocked service and MockMvc with the controller and the error handler.
     */
    @BeforeEach
    void setUp() {
        service = Mockito.mock(RoleDistributionService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new RoleDistributionController(service))
                .setControllerAdvice(new ApiErrorHandler()).build();
    }

    @Test
    @DisplayName("GET returns the distribution")
    void getDistribution() throws Exception {
        // A small response: one student, one role, one group
        Member member = new Member("12345", "Ana", 16.5, "Leader", 1);
        when(service.getDistribution(1L)).thenReturn(new RoleDistributionResponse(1L, 1, 2, 1, List.of(),
                List.of(new RoleSummary("Leader", 1, List.of(member))),
                List.of(new GroupSummary(1, 16.5, List.of(member)))));

        // jsonPath reads fields of the JSON: $ is the root, [0] the first element of a list
        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numberOfGroups").value(1))
                .andExpect(jsonPath("$.roles[0].role").value("Leader"))
                .andExpect(jsonPath("$.roles[0].students[0].preferenceRank").value(1))
                .andExpect(jsonPath("$.groups[0].members[0].studentNumber").value("12345"))
                .andExpect(jsonPath("$.groups[0].gradeAverage").value(16.5));
    }

    @Test
    @DisplayName("GET returns 404 with { error } when there is no configuration")
    void notFound() throws Exception {
        when(service.getDistribution(1L)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Sem configuração"));

        // Without RoleDistributionController in ApiErrorHandler this would not come out as { "error": ... }
        mockMvc.perform(get(URL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Sem configuração"));
    }

    @Test
    @DisplayName("GET returns 400 with { error } when the unit has no students")
    void noStudents() throws Exception {
        when(service.getDistribution(1L)).thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sem alunos"));

        mockMvc.perform(get(URL))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Sem alunos"));
    }
}
