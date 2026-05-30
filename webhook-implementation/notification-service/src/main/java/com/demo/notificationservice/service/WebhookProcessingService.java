package com.demo.notificationservice.service;

import com.demo.notificationservice.model.Notification;
import com.demo.notificationservice.model.WebhookEvent;
import com.demo.notificationservice.repository.NotificationRepository;
import com.demo.notificationservice.repository.WebhookEventRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class WebhookProcessingService {

    private final WebhookEventRepository eventRepository;
    private final NotificationRepository notificationRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public WebhookEvent process(String eventId, String eventType, String rawPayload) {
        // Idempotency check: ignore duplicate events
        if (eventRepository.existsByEventId(eventId)) {
            log.warn("Duplicate webhook event received: {}", eventId);
            WebhookEvent duplicate = new WebhookEvent();
            duplicate.setEventId(eventId);
            duplicate.setEventType(eventType);
            duplicate.setRawPayload(rawPayload);
            duplicate.setStatus(WebhookEvent.ProcessingStatus.DUPLICATE);
            return eventRepository.save(duplicate);
        }

        WebhookEvent event = new WebhookEvent();
        event.setEventId(eventId);
        event.setEventType(eventType);
        event.setRawPayload(rawPayload);
        event.setStatus(WebhookEvent.ProcessingStatus.RECEIVED);
        eventRepository.save(event);

        try {
            handleEvent(event, rawPayload);
            event.setStatus(WebhookEvent.ProcessingStatus.PROCESSED);
            event.setProcessedAt(LocalDateTime.now());
        } catch (Exception e) {
            log.error("Failed to process webhook event {}: {}", eventId, e.getMessage());
            event.setStatus(WebhookEvent.ProcessingStatus.FAILED);
            event.setErrorMessage(e.getMessage());
        }

        return eventRepository.save(event);
    }

    private void handleEvent(WebhookEvent event, String rawPayload) throws Exception {
        JsonNode root = objectMapper.readTree(rawPayload);
        JsonNode data = root.path("data");

        switch (event.getEventType()) {
            case "order.created" -> handleOrderCreated(event, data);
            case "order.status_changed" -> handleOrderStatusChanged(event, data);
            default -> log.info("Unhandled event type: {}", event.getEventType());
        }
    }

    private void handleOrderCreated(WebhookEvent event, JsonNode data) {
        String email = data.path("customerEmail").asText();
        String orderId = data.path("orderId").asText();
        String product = data.path("productName").asText();
        String amount = data.path("amount").asText();

        Notification notification = new Notification();
        notification.setWebhookEventId(event.getId());
        notification.setRecipient(email);
        notification.setSubject("Order Confirmation - " + orderId);
        notification.setMessage(String.format(
                "Dear customer, your order for '%s' worth $%s has been received. Order ID: %s",
                product, amount, orderId
        ));
        notificationRepository.save(notification);

        log.info("Notification created for new order {} -> {}", orderId, email);
    }

    private void handleOrderStatusChanged(WebhookEvent event, JsonNode data) {
        String email = data.path("customerEmail").asText();
        String orderId = data.path("orderId").asText();
        String newStatus = data.path("newStatus").asText();

        Notification notification = new Notification();
        notification.setWebhookEventId(event.getId());
        notification.setRecipient(email);
        notification.setSubject("Order Status Update - " + orderId);
        notification.setMessage(String.format(
                "Your order %s status changed to: %s",
                orderId, newStatus
        ));
        notificationRepository.save(notification);

        log.info("Notification created for order status change {} -> {}", orderId, newStatus);
    }
}
