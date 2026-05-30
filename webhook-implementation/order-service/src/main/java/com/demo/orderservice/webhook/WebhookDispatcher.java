package com.demo.orderservice.webhook;

import com.demo.orderservice.model.WebhookDeliveryLog;
import com.demo.orderservice.model.WebhookRegistration;
import com.demo.orderservice.repository.WebhookDeliveryLogRepository;
import com.demo.orderservice.repository.WebhookRegistrationRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class WebhookDispatcher {

    private final WebhookRegistrationRepository registrationRepository;
    private final WebhookDeliveryLogRepository deliveryLogRepository;
    private final WebhookSigner signer;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule());

    @Async
    public void dispatch(String eventType, String orderId, Object data) {
        String eventId = UUID.randomUUID().toString();
        WebhookEvent event = new WebhookEvent(eventId, eventType, java.time.LocalDateTime.now(), data);

        List<WebhookRegistration> registrations = registrationRepository.findByActiveTrue();

        if (registrations.isEmpty()) {
            log.info("No active webhook registrations — skipping dispatch for event {}", eventId);
            return;
        }

        String payload;
        try {
            payload = objectMapper.writeValueAsString(event);
        } catch (Exception e) {
            log.error("Failed to serialize webhook event", e);
            return;
        }

        for (WebhookRegistration registration : registrations) {
            sendWithRetry(registration, event, orderId, payload, 3);
        }
    }

    private void sendWithRetry(WebhookRegistration registration, WebhookEvent event,
                                String orderId, String payload, int maxAttempts) {
        String signature = signer.sign(payload, registration.getSecret());

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(registration.getUrl()))
                        .header("Content-Type", "application/json")
                        .header("X-Webhook-Signature", signature)
                        .header("X-Webhook-Event-Id", event.getEventId())
                        .header("X-Webhook-Event-Type", event.getEventType())
                        .POST(HttpRequest.BodyPublishers.ofString(payload))
                        .timeout(Duration.ofSeconds(10))
                        .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

                boolean success = response.statusCode() >= 200 && response.statusCode() < 300;
                logDelivery(registration.getId(), event, orderId, response.statusCode(), success, null);

                if (success) {
                    log.info("Webhook delivered: eventId={} url={} status={}", event.getEventId(), registration.getUrl(), response.statusCode());
                    return;
                }

                log.warn("Webhook attempt {}/{} failed: status={}", attempt, maxAttempts, response.statusCode());

            } catch (Exception e) {
                log.warn("Webhook attempt {}/{} error: {}", attempt, maxAttempts, e.getMessage());
                if (attempt == maxAttempts) {
                    logDelivery(registration.getId(), event, orderId, 0, false, e.getMessage());
                }
            }

            if (attempt < maxAttempts) {
                try {
                    // exponential backoff: 1s, 2s, 4s
                    Thread.sleep(1000L * (long) Math.pow(2, attempt - 1));
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private void logDelivery(String registrationId, WebhookEvent event, String orderId,
                              int statusCode, boolean success, String errorMessage) {
        WebhookDeliveryLog log = new WebhookDeliveryLog();
        log.setWebhookRegistrationId(registrationId);
        log.setEventId(event.getEventId());
        log.setEventType(event.getEventType());
        log.setOrderId(orderId);
        log.setHttpStatusCode(statusCode);
        log.setSuccess(success);
        log.setErrorMessage(errorMessage);
        deliveryLogRepository.save(log);
    }
}
