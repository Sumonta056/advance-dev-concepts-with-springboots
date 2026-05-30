package com.demo.orderservice.service;

import com.demo.orderservice.model.Order;
import com.demo.orderservice.repository.OrderRepository;
import com.demo.orderservice.webhook.WebhookDispatcher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {

    private final OrderRepository orderRepository;
    private final WebhookDispatcher webhookDispatcher;

    @Transactional
    public Order createOrder(Order order) {
        Order saved = orderRepository.save(order);
        log.info("Order created: {}", saved.getId());

        // Fire webhook asynchronously after order is saved
        webhookDispatcher.dispatch("order.created", saved.getId(), Map.of(
                "orderId", saved.getId(),
                "customerName", saved.getCustomerName(),
                "customerEmail", saved.getCustomerEmail(),
                "productName", saved.getProductName(),
                "amount", saved.getAmount(),
                "status", saved.getStatus().name(),
                "createdAt", saved.getCreatedAt().toString()
        ));

        return saved;
    }

    @Transactional
    public Order updateStatus(String orderId, Order.OrderStatus newStatus) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Order not found: " + orderId));

        Order.OrderStatus previousStatus = order.getStatus();
        order.setStatus(newStatus);
        Order saved = orderRepository.save(order);

        webhookDispatcher.dispatch("order.status_changed", saved.getId(), Map.of(
                "orderId", saved.getId(),
                "previousStatus", previousStatus.name(),
                "newStatus", newStatus.name(),
                "customerEmail", saved.getCustomerEmail()
        ));

        return saved;
    }

    public List<Order> getAllOrders() {
        return orderRepository.findAll();
    }

    public Order getOrder(String orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Order not found: " + orderId));
    }
}
