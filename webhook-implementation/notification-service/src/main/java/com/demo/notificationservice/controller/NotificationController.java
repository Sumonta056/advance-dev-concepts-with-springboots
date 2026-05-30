package com.demo.notificationservice.controller;

import com.demo.notificationservice.model.Notification;
import com.demo.notificationservice.model.WebhookEvent;
import com.demo.notificationservice.service.NotificationQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationQueryService queryService;

    @GetMapping
    public ResponseEntity<List<Notification>> getForRecipient(@RequestParam String email) {
        return ResponseEntity.ok(queryService.getNotificationsForRecipient(email));
    }

    @GetMapping("/events")
    public ResponseEntity<List<WebhookEvent>> getAllEvents() {
        return ResponseEntity.ok(queryService.getAllWebhookEvents());
    }
}
