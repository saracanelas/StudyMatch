package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.StudentProfileResponse;
import com.studymatch.studymatch.dto.StudentProfileResponse.ProfileStatus;
import com.studymatch.studymatch.dto.StudentProfileResponse.UnitGrade;
import com.studymatch.studymatch.service.StudentProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class StudentProfileControllerTest {

    private StudentProfileService studentProfileService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        studentProfileService = Mockito.mock(StudentProfileService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new StudentProfileController(studentProfileService)).build();
    }

    @Test
    @DisplayName("GET /api/students/{id}/profile returns the grades and the average")
    void getProfile() throws Exception {
        when(studentProfileService.calculateProfile(1L)).thenReturn(new StudentProfileResponse(
                1L, "2024001", ProfileStatus.GRADES, 16.0, List.of(new UnitGrade(2L, "SQ", "Software Quality", 6, 16.0))));

        mockMvc.perform(get("/api/students/1/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numberStudent").value("2024001"))
                .andExpect(jsonPath("$.status").value("GRADES"))
                .andExpect(jsonPath("$.gradeAverage").value(16.0))
                .andExpect(jsonPath("$.grades[0].codeUnit").value("SQ"))
                .andExpect(jsonPath("$.grades[0].grade").value(16.0));
    }

    @Test
    @DisplayName("GET /api/students/{id}/profile returns an empty profile for a student without grades")
    void getEmptyProfile() throws Exception {
        when(studentProfileService.calculateProfile(1L)).thenReturn(
                new StudentProfileResponse(1L, "2024001", ProfileStatus.EMPTY, null, List.of()));

        mockMvc.perform(get("/api/students/1/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EMPTY"))
                .andExpect(jsonPath("$.gradeAverage").value(nullValue()))
                .andExpect(jsonPath("$.grades").isEmpty());
    }

    @Test
    @DisplayName("GET /api/students/{id}/profile returns 404 with the error message for an unknown student")
    void unknownStudent() throws Exception {
        when(studentProfileService.calculateProfile(9L))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Estudante 9 não encontrado"));

        mockMvc.perform(get("/api/students/9/profile"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Estudante 9 não encontrado"));
    }
}
