package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.TeacherRequest;
import com.studymatch.studymatch.dto.TeacherResponse;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.repository.TeacherRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TeacherServiceTest {

    private TeacherRepository teacherRepository;
    private TeacherService service;

    @BeforeEach
    void setUp() {
        teacherRepository = Mockito.mock(TeacherRepository.class);
        service = new TeacherService(teacherRepository);
        when(teacherRepository.save(any(Teacher.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static TeacherRequest request(String name, String email) {
        return new TeacherRequest(name, email);
    }

    private static Teacher teacher(Long id, String name, String email) {
        return new Teacher(id, name, email);
    }

    @Test
    @DisplayName("getAllTeachers returns the repository content as responses")
    void getAll() {
        when(teacherRepository.findAll()).thenReturn(List.of(
                teacher(1L, "Rui", "rui@x.pt"),
                teacher(2L, "Rita", "rita@x.pt")));

        assertEquals(List.of(
                        new TeacherResponse(1L, "Rui", "rui@x.pt"),
                        new TeacherResponse(2L, "Rita", "rita@x.pt")),
                service.getAllTeachers());
    }

    @Test
    @DisplayName("getTeacherById returns the teacher, or 404 when it does not exist")
    void getById() {
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(teacher(1L, "Rui", "rui@x.pt")));
        when(teacherRepository.findById(99L)).thenReturn(Optional.empty());

        assertEquals(new TeacherResponse(1L, "Rui", "rui@x.pt"), service.getTeacherById(1L));
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.getTeacherById(99L));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    @DisplayName("createTeacher trims the data, lowercases the e-mail and starts without id")
    void createTeacher() {
        TeacherResponse created = service.createTeacher(request(" Rui Silva ", " Rui@StudyMatch.pt "));

        assertNull(created.idTeacher());
        assertEquals("Rui Silva", created.nameTeacher());
        assertEquals("rui@studymatch.pt", created.emailTeacher());
        verify(teacherRepository).findByEmailTeacher("rui@studymatch.pt");
    }

    @Test
    @DisplayName("createTeacher refuses an e-mail already in use (409)")
    void createDuplicateEmail() {
        when(teacherRepository.findByEmailTeacher("rui@x.pt")).thenReturn(teacher(5L, "Other", "rui@x.pt"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.createTeacher(request("Rui", "rui@x.pt")));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(teacherRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateTeacher changes the data and keeps its own e-mail")
    void updateTeacher() {
        Teacher stored = teacher(1L, "Rui", "rui@x.pt");
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(stored));
        when(teacherRepository.findByEmailTeacher("rui@x.pt")).thenReturn(stored);

        TeacherResponse result = service.updateTeacher(1L, request("Rui Silva", "rui@x.pt"));

        assertEquals(new TeacherResponse(1L, "Rui Silva", "rui@x.pt"), result);
        assertEquals("Rui Silva", stored.getNameTeacher());
    }

    @Test
    @DisplayName("updateTeacher refuses an e-mail used by another teacher and 404s for a missing teacher")
    void updateErrors() {
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(teacher(1L, "Rui", "rui@x.pt")));
        when(teacherRepository.findByEmailTeacher("rita@x.pt")).thenReturn(teacher(2L, "Rita", "rita@x.pt"));
        when(teacherRepository.findById(99L)).thenReturn(Optional.empty());

        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.updateTeacher(1L, request("Rui", "rita@x.pt"))).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> service.updateTeacher(99L, request("Rui", "rui@x.pt"))).getStatusCode());
    }
}