package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.ColdStartDistributionResponse;
import com.studymatch.studymatch.dto.RoleDistributionResponse.GroupSummary;
import com.studymatch.studymatch.dto.RoleDistributionResponse.Member;
import com.studymatch.studymatch.service.ColdStartDistributionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Tests of {@link ColdStartDistributionController}, with the service mocked.
 */
class ColdStartDistributionControllerTest {

    private static final String URL = "/api/assignments/1/cold-start-distribution";

    private ColdStartDistributionService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = Mockito.mock(ColdStartDistributionService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new ColdStartDistributionController(service))
                .setControllerAdvice(new ApiErrorHandler()).build();
    }

    @Test
    @DisplayName("GET returns the groups with the profile of each member and who did not answer the quiz")
    void getDistribution() throws Exception {
        when(service.getDistribution(1L)).thenReturn(new ColdStartDistributionResponse(1L, 2, 2, 1, List.of("2"),
                List.of(new GroupSummary(1, null, List.of(new Member("1", "Ana", null, "LEADER", null),
                        new Member("2", "Bruno", null, null, null))))));

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numberOfGroups").value(1))
                .andExpect(jsonPath("$.studentsWithoutQuiz[0]").value("2"))
                .andExpect(jsonPath("$.groups[0].members[0].role").value("LEADER"))
                .andExpect(jsonPath("$.groups[0].members[1].role").doesNotExist());
    }

    @Test
    @DisplayName("GET returns 409 with { error } when the unit forms its groups by roles")
    void rolesConfiguration() throws Exception {
        when(service.getDistribution(1L)).thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Por roles"));

        mockMvc.perform(get(URL))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Por roles"));
    }
}
