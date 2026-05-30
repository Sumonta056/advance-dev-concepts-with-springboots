package com.demo.orderservice.controller;

import com.demo.orderservice.model.WebhookDeliveryLog;
import com.demo.orderservice.model.WebhookRegistration;
import com.demo.orderservice.service.WebhookRegistrationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/webhooks")
@RequiredArgsConstructor
public class WebhookRegistrationController {

    private final WebhookRegistrationService service;

    @PostMapping("/register")
    public ResponseEntity<WebhookRegistration> register(@RequestBody Map<String, String> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.register(body.get("url")));
    }

    @GetMapping
    public ResponseEntity<List<WebhookRegistration>> listAll() {
        return ResponseEntity.ok(service.listAll());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deactivate(@PathVariable String id) {
        service.deactivate(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/logs/{orderId}")
    public ResponseEntity<List<WebhookDeliveryLog>> getLogs(@PathVariable String orderId) {
        return ResponseEntity.ok(service.getDeliveryLogs(orderId));
    }
}
