package com.demo.rabbitmqdemo.consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

import com.demo.rabbitmqdemo.config.RabbitMQConfig;
import com.demo.rabbitmqdemo.model.OrderMessage;

@Service
public class NotificationConsumer {

  private static final Logger log = LoggerFactory.getLogger(NotificationConsumer.class);

  /**
   * This listens on a DIFFERENT queue (notification.queue).
   * Same exchange, different routing key → different queue → different consumer.
   */
  @RabbitListener(queues = RabbitMQConfig.NOTIFICATION_QUEUE)
  public void handleNotification(OrderMessage order) {
    log.info("<<< CONSUMER [Notification]: Received notification event!");
    log.info("<<< CONSUMER [Notification]: Sending email to customer '{}' for order '{}'",
        order.getCustomerName(), order.getOrderId());

    // Simulate sending an email/SMS notification
    simulateSendingNotification(order);

    log.info("<<< CONSUMER [Notification]: Notification sent successfully for order {}!",
        order.getOrderId());
  }

  private void simulateSendingNotification(OrderMessage order) {
    try {
      Thread.sleep(1000);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
    log.info("    [Email] Dear {}, your order '{}' for {} x {} (${}) has been received!",
        order.getCustomerName(),
        order.getOrderId(),
        order.getQuantity(),
        order.getProduct(),
        order.getTotalPrice());
  }
}
