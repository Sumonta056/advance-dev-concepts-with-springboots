package com.demo.orderservice.service;

import com.demo.orderservice.model.WebhookDeliveryLog;
import com.demo.orderservice.model.WebhookRegistration;
import com.demo.orderservice.repository.WebhookDeliveryLogRepository;
import com.demo.orderservice.repository.WebhookRegistrationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WebhookRegistrationService {

    private final WebhookRegistrationRepository registrationRepository;
    private final WebhookDeliveryLogRepository deliveryLogRepository;

    public WebhookRegistration register(String url) {
        WebhookRegistration reg = new WebhookRegistration();
        reg.setUrl(url);
        reg.setSecret(UUID.randomUUID().toString().replace("-", ""));
        return registrationRepository.save(reg);
    }

    public List<WebhookRegistration> listAll() {
        return registrationRepository.findAll();
    }

    public void deactivate(String id) {
        WebhookRegistration reg = registrationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Registration not found"));
        reg.setActive(false);
        registrationRepository.save(reg);
    }

    public List<WebhookDeliveryLog> getDeliveryLogs(String orderId) {
        return deliveryLogRepository.findByOrderIdOrderByDeliveredAtDesc(orderId);
    }
}
