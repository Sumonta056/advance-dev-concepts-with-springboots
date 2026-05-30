package com.demo.notificationservice.service;

import com.demo.notificationservice.model.Notification;
import com.demo.notificationservice.model.WebhookEvent;
import com.demo.notificationservice.repository.NotificationRepository;
import com.demo.notificationservice.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificationQueryService {

    private final NotificationRepository notificationRepository;
    private final WebhookEventRepository eventRepository;

    public List<Notification> getNotificationsForRecipient(String email) {
        return notificationRepository.findByRecipientOrderByCreatedAtDesc(email);
    }

    public List<WebhookEvent> getAllWebhookEvents() {
        return eventRepository.findAll();
    }
}
