package com.demo.notificationservice.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "webhook_events")
@Data
@NoArgsConstructor
public class WebhookEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(unique = true)
    private String eventId;     // from X-Webhook-Event-Id header (idempotency key)

    private String eventType;   // e.g. order.created, order.status_changed

    @Column(columnDefinition = "TEXT")
    private String rawPayload;  // full JSON body received

    @Enumerated(EnumType.STRING)
    private ProcessingStatus status;

    private String errorMessage;
    private LocalDateTime receivedAt;
    private LocalDateTime processedAt;

    @PrePersist
    public void prePersist() {
        this.receivedAt = LocalDateTime.now();
        if (this.status == null) {
            this.status = ProcessingStatus.RECEIVED;
        }
    }

    public enum ProcessingStatus {
        RECEIVED, PROCESSED, DUPLICATE, FAILED
    }
}
