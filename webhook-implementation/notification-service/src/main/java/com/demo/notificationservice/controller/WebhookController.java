package com.demo.notificationservice.controller;

import com.demo.notificationservice.model.WebhookEvent;
import com.demo.notificationservice.security.WebhookSignatureVerifier;
import com.demo.notificationservice.service.WebhookProcessingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/webhooks")
@RequiredArgsConstructor
@Slf4j
public class WebhookController {

    private final WebhookSignatureVerifier signatureVerifier;
    private final WebhookProcessingService processingService;

    @PostMapping("/orders")
    public ResponseEntity<Map<String, String>> receiveOrderWebhook(
            @RequestHeader("X-Webhook-Signature") String signature,
            @RequestHeader("X-Webhook-Event-Id") String eventId,
            @RequestHeader("X-Webhook-Event-Type") String eventType,
            @RequestBody String rawPayload) {

        log.info("Webhook received: eventId={} type={}", eventId, eventType);

        // Step 1: Verify the signature
        if (!signatureVerifier.verify(rawPayload, signature)) {
            log.warn("Invalid signature for eventId={}", eventId);
            return ResponseEntity.status(401).body(Map.of("error", "Invalid signature"));
        }

        // Step 2: Process the event
        WebhookEvent event = processingService.process(eventId, eventType, rawPayload);

        log.info("Webhook processed: eventId={} status={}", eventId, event.getStatus());
        return ResponseEntity.ok(Map.of(
                "received", "true",
                "eventId", eventId,
                "status", event.getStatus().name()
        ));
    }
}
