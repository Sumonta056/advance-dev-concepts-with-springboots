package com.demo.rabbitmqdemo.controller;

import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.demo.rabbitmqdemo.model.OrderMessage;
import com.demo.rabbitmqdemo.producer.OrderProducer;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

  private static final Logger log = LoggerFactory.getLogger(OrderController.class);

  private final OrderProducer orderProducer;

  public OrderController(OrderProducer orderProducer) {
    this.orderProducer = orderProducer;
  }

  /**
   * POST /api/orders
   * Creates an order and sends it to RabbitMQ for async processing.
   *
   * Example request body:
   * {
   * "customerName": "John Doe",
   * "product": "Laptop",
   * "quantity": 1,
   * "totalPrice": 999.99
   * }
   */
  @PostMapping
  public ResponseEntity<Map<String, String>> placeOrder(@RequestBody OrderMessage order) {
    // Generate a unique order ID
    String orderId = UUID.randomUUID().toString().substring(0, 8);
    order.setOrderId(orderId);
    order.setStatus("CREATED");

    log.info("=== REST API: New order received: {} ===", order);

    // Send to order processing queue
    orderProducer.sendOrderCreatedEvent(order);

    // Send to notification queue
    orderProducer.sendNotificationEvent(order);

    // Return immediately — processing happens ASYNC via RabbitMQ!
    return ResponseEntity.ok(Map.of(
        "message", "Order placed successfully! It will be processed asynchronously.",
        "orderId", orderId,
        "status", "QUEUED"));
  }

  /**
   * GET /api/orders/test
   * A quick test endpoint that sends a sample order.
   */
  @GetMapping("/test")
  public ResponseEntity<Map<String, String>> testOrder() {
    OrderMessage sampleOrder = new OrderMessage(
        UUID.randomUUID().toString().substring(0, 8),
        "Test Customer",
        "Spring Boot Book",
        2,
        49.99);

    orderProducer.sendOrderCreatedEvent(sampleOrder);
    orderProducer.sendNotificationEvent(sampleOrder);

    return ResponseEntity.ok(Map.of(
        "message", "Test order sent to RabbitMQ!",
        "orderId", sampleOrder.getOrderId(),
        "hint", "Check the application logs to see consumers processing the message."));
  }
}
