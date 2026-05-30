package com.demo.orderservice.webhook;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class WebhookEvent {
    private String eventId;
    private String eventType;
    private LocalDateTime occurredAt;
    private Object data;
}
