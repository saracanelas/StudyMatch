package com.studymatch.studymatch.service;

import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.Notification;
import com.studymatch.studymatch.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationServiceTest {

    private NotificationRepository repository;
    private NotificationService service;
    private final CurricularUnit unit = new CurricularUnit(1L, "SQ", "Software Quality");
    private final GroupAssignment assignment = new GroupAssignment(unit, "2026/27", "Projeto 1", null);

    @BeforeEach
    void setUp() {
        repository = Mockito.mock(NotificationRepository.class);
        service = new NotificationService(repository);
    }

    @Test
    @DisplayName("notifyConfigurationOpened creates one unread notification per student")
    @SuppressWarnings("unchecked")
    void notifiesEveryStudent() {
        service.notifyConfigurationOpened(assignment, List.of("111", "222"));

        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(captor.capture());
        List<Notification> saved = captor.getValue();
        assertEquals(List.of("111", "222"), saved.stream().map(Notification::getStudentNumber).toList());
        assertTrue(saved.stream().noneMatch(Notification::isRead));
        assertTrue(saved.get(0).getMessage().contains("SQ"));
        assertEquals(1L, saved.get(0).getIdUnit());
    }

    @Test
    @DisplayName("Every notification names the assignment and the unit, and talks to the student with \"tu\"")
    @SuppressWarnings("unchecked")
    void messagesNameTheAssignment() {
        // One student, the four kinds of notification about "Projeto 1" of SQ
        service.notifyConfigurationOpened(assignment, List.of("111"));
        service.notifyColdStartOpened(assignment, List.of("111"));
        service.notifyConfigurationDeleted(assignment, List.of("111"));
        service.notifyGroupsDeleted(assignment, List.of("111"));

        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository, times(4)).saveAll(captor.capture());
        List<String> messages = captor.getAllValues().stream().map(list -> list.get(0).getMessage()).toList();
        // Each message says which assignment of which unit it is about (issue #115)
        assertTrue(messages.stream().allMatch(message ->
                message.contains("trabalho \"Projeto 1\" da UC SQ - Software Quality")), messages.toString());
        // The exact wording, in "tu" because it is read by students
        assertEquals("Foi aberta a configuração de grupos do trabalho \"Projeto 1\" da UC SQ - Software Quality. "
                + "Já podes ordenar as tuas preferências de roles.", messages.get(0));
        assertEquals("Os grupos do trabalho \"Projeto 1\" da UC SQ - Software Quality vão ser formados a partir do "
                + "quiz inicial. Se ainda não respondeste, responde ao quiz.", messages.get(1));
        assertEquals("A configuração de grupos do trabalho \"Projeto 1\" da UC SQ - Software Quality foi eliminada, "
                + "juntamente com as tuas preferências e os grupos. Vais receber uma notificação quando houver uma "
                + "nova configuração.", messages.get(2));
        assertEquals("Os grupos do trabalho \"Projeto 1\" da UC SQ - Software Quality foram eliminados e vão ser "
                + "formados de novo.", messages.get(3));
    }

    @Test
    @DisplayName("The longest notification still fits the column, with the longest names allowed")
    @SuppressWarnings("unchecked")
    void longestMessageFits() {
        // Unit code (12), unit name (50) and assignment name at their maximum lengths
        CurricularUnit longUnit = new CurricularUnit(2L, "X".repeat(12), "N".repeat(50));
        GroupAssignment longAssignment = new GroupAssignment(longUnit, "2026/27",
                "A".repeat(GroupAssignment.MAX_NAME_LENGTH), null);

        service.notifyConfigurationDeleted(longAssignment, List.of("111"));

        // The column holds 500 characters
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(captor.capture());
        assertTrue(captor.getValue().get(0).getMessage().length() <= 500);
    }

    @Test
    @DisplayName("getNotifications returns the student's notifications")
    void getNotifications() {
        Notification notification = new Notification("111", unit, "Olá");
        when(repository.findByStudentNumberOrderByCreatedAtDescIdNotificationDesc("111"))
                .thenReturn(List.of(notification));

        assertEquals(List.of(notification), service.getNotifications("111"));
    }

    @Test
    @DisplayName("markAsRead marks the student's notification as read")
    void markAsRead() {
        Notification notification = new Notification("111", unit, "Olá");
        when(repository.findByIdNotificationAndStudentNumber(5L, "111")).thenReturn(Optional.of(notification));

        assertTrue(service.markAsRead("111", 5L).isRead());
    }

    @Test
    @DisplayName("markAsRead returns 404 for a notification of another student")
    void markAsReadNotFound() {
        when(repository.findByIdNotificationAndStudentNumber(5L, "222")).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.markAsRead("222", 5L));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }
}
