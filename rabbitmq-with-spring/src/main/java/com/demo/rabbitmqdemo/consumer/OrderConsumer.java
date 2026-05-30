package com.demo.rabbitmqdemo.consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

import com.demo.rabbitmqdemo.config.RabbitMQConfig;
import com.demo.rabbitmqdemo.model.OrderMessage;

@Service
public class OrderConsumer {

  private static final Logger log = LoggerFactory.getLogger(OrderConsumer.class);

  /**
   * This method is AUTOMATICALLY called by Spring when a message arrives
   * in the "order.queue". You don't call this yourself — RabbitMQ triggers it.
   */
  @RabbitListener(queues = RabbitMQConfig.ORDER_QUEUE)
  public void handleOrderCreated(OrderMessage order) {
    log.info("<<< CONSUMER [Order]: Received message from queue [{}]", RabbitMQConfig.ORDER_QUEUE);
    log.info("<<< CONSUMER [Order]: Processing order: {}", order);

    // Simulate processing time
    simulateWork(2000);

    order.setStatus("PROCESSED");
    log.info("<<< CONSUMER [Order]: Order {} has been PROCESSED!", order.getOrderId());
  }

  private void simulateWork(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
