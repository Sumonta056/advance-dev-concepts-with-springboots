package com.demo.orderservice.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "webhook_delivery_logs")
@Data
@NoArgsConstructor
public class WebhookDeliveryLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    private String webhookRegistrationId;
    private String eventId;
    private String eventType;
    private String orderId;
    private int httpStatusCode;
    private boolean success;
    private String errorMessage;
    private LocalDateTime deliveredAt;

    @PrePersist
    public void prePersist() {
        this.deliveredAt = LocalDateTime.now();
    }
}
