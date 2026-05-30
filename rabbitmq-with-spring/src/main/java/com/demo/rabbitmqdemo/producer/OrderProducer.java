package com.demo.rabbitmqdemo.producer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import com.demo.rabbitmqdemo.config.RabbitMQConfig;
import com.demo.rabbitmqdemo.model.OrderMessage;

@Service
public class OrderProducer {

  private static final Logger log = LoggerFactory.getLogger(OrderProducer.class);

  private final RabbitTemplate rabbitTemplate;

  public OrderProducer(RabbitTemplate rabbitTemplate) {
    this.rabbitTemplate = rabbitTemplate;
  }

  /**
   * Sends an order message to the ORDER queue.
   * This simulates: "An order was placed, process it."
   */
  public void sendOrderCreatedEvent(OrderMessage order) {
    log.info(">>> PRODUCER: Sending order to queue [{}] with routing key [{}]",
        RabbitMQConfig.ORDER_QUEUE, RabbitMQConfig.ORDER_ROUTING_KEY);
    log.info(">>> PRODUCER: Order details = {}", order);

    rabbitTemplate.convertAndSend(
        RabbitMQConfig.ORDER_EXCHANGE, // which exchange to send to
        RabbitMQConfig.ORDER_ROUTING_KEY, // routing key determines which queue gets it
        order // the message payload (converted to JSON)
    );

    log.info(">>> PRODUCER: Message sent successfully!");
  }

  /**
   * Sends a notification event (same order, different routing key).
   * This demonstrates how ONE exchange can route to MULTIPLE queues.
   */
  public void sendNotificationEvent(OrderMessage order) {
    log.info(">>> PRODUCER: Sending notification event with routing key [{}]",
        RabbitMQConfig.NOTIFICATION_ROUTING_KEY);

    rabbitTemplate.convertAndSend(
        RabbitMQConfig.ORDER_EXCHANGE,
        RabbitMQConfig.NOTIFICATION_ROUTING_KEY,
        order);

    log.info(">>> PRODUCER: Notification event sent!");
  }
}
