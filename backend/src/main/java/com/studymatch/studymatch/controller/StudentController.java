package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.GroupAssignmentResponse;
import com.studymatch.studymatch.model.GroupFormationMode;
import com.studymatch.studymatch.model.Notification;
import com.studymatch.studymatch.service.GroupAssignmentService;
import com.studymatch.studymatch.service.NotificationService;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;

/**
 * What a student can see: their group assignments and their notifications.
 * Temporary: the student is identified by the number in the URL until students can log in.
 */
@RestController
@RequestMapping("/api/students/{studentNumber}")
@PreAuthorize("@access.isOwnStudentNumber(#studentNumber)")
public class StudentController {

    private final GroupAssignmentService assignmentService;
    private final NotificationService notificationService;

    /**
     * Receives the services used to find the assignments and notifications of a student.
     */
    public StudentController(GroupAssignmentService assignmentService, NotificationService notificationService) {
        this.assignmentService = assignmentService;
        this.notificationService = notificationService;
    }

    /**
     * GET /api/students/{studentNumber}/assignments - the configured group assignments of the current academic year
     * that are not archived, in the units where the student is enrolled this year (issue #115).
     * With ?mode=ROLES only the assignments where roles can be ranked (the role preferences page); without it,
     * every one, cold start included (the "my group" page).
     */
    @GetMapping("/assignments")
    public List<GroupAssignmentResponse> getAssignments(@PathVariable String studentNumber,
                                                        @RequestParam(required = false) GroupFormationMode mode) {
        return assignmentService.getStudentAssignments(studentNumber, mode);
    }

    /**
     * GET /api/students/{studentNumber}/notifications - notifications of the student, newest first.
     */
    @GetMapping("/notifications")
    public List<Notification> getNotifications(@PathVariable String studentNumber) {
        return notificationService.getNotifications(studentNumber);
    }

    /**
     * PATCH /api/students/{studentNumber}/notifications/{id}/read - marks a notification as read, or 404.
     */
    @PatchMapping("/notifications/{idNotification}/read")
    public Notification markAsRead(@PathVariable String studentNumber, @PathVariable Long idNotification) {
        return notificationService.markAsRead(studentNumber, idNotification);
    }
}
