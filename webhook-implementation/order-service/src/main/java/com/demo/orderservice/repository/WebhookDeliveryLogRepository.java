package com.demo.orderservice.repository;

import com.demo.orderservice.model.WebhookDeliveryLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WebhookDeliveryLogRepository extends JpaRepository<WebhookDeliveryLog, String> {
    List<WebhookDeliveryLog> findByOrderIdOrderByDeliveredAtDesc(String orderId);
}
