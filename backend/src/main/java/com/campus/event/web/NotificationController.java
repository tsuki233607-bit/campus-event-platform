package com.campus.event.web;

import com.campus.event.dto.Views;
import com.campus.event.security.UserPrincipal;
import com.campus.event.service.NotificationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public Views.NotificationPage list(@AuthenticationPrincipal UserPrincipal actor,
                                       @RequestParam(required = false) Boolean unreadOnly,
                                       @RequestParam(required = false) Integer page,
                                       @RequestParam(required = false) Integer size) {
        return notificationService.list(actor, Boolean.TRUE.equals(unreadOnly), page, size);
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount(@AuthenticationPrincipal UserPrincipal actor) {
        return Map.of("count", notificationService.unreadCount(actor));
    }

    @PostMapping("/{id}/read")
    public Map<String, Long> markRead(@AuthenticationPrincipal UserPrincipal actor, @PathVariable long id) {
        return Map.of("unreadCount", notificationService.markRead(actor, id));
    }

    @PostMapping("/read-all")
    public Map<String, Long> markAllRead(@AuthenticationPrincipal UserPrincipal actor) {
        return Map.of("unreadCount", notificationService.markAllRead(actor));
    }
}
