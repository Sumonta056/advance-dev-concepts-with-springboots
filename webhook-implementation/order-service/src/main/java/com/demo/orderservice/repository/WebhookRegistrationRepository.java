package com.demo.orderservice.repository;

import com.demo.orderservice.model.WebhookRegistration;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WebhookRegistrationRepository extends JpaRepository<WebhookRegistration, String> {
    List<WebhookRegistration> findByActiveTrue();
}
