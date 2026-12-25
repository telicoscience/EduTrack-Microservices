package br.com.telico.notification_service.controller;

import java.util.List;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.notification_service.dto.NotificationResponse;
import br.com.telico.notification_service.dto.UnreadCountResponse;
import br.com.telico.notification_service.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:8088", "http://127.0.0.1:8088"})
@RestController
@RequestMapping("/notifications")
@Tag(name = "Notifications", description = "Authorized event-driven academic notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    @Operation(
            summary = "List authorized notifications",
            description = "Returns notifications scoped to the caller's role (MANAGER, TEACHER, STUDENT, or active GUARDIAN)."
    )
    public List<NotificationResponse> findAll(
            @RequestParam(required = false) Long studentId,
            @RequestParam(required = false) String eventType,
            @RequestParam(defaultValue = "false") boolean unreadOnly
    ) {
        return notificationService.findAll(studentId, eventType, unreadOnly);
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Count unread authorized notifications")
    public UnreadCountResponse countUnread(@RequestParam(required = false) Long studentId) {
        return notificationService.countUnread(studentId);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a notification by ID", description = "Enforces role and dependent ownership checks.")
    public NotificationResponse findById(@PathVariable Long id) {
        return notificationService.findById(id);
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Mark a notification as read", description = "Marks the notification read after verifying caller access.")
    public NotificationResponse markAsRead(@PathVariable Long id) {
        return notificationService.markAsRead(id);
    }
}
