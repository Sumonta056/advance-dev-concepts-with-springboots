package com.demo.rabbitmqdemo.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

  // ===== QUEUE NAMES =====
  public static final String ORDER_QUEUE = "order.queue";
  public static final String NOTIFICATION_QUEUE = "notification.queue";

  // ===== EXCHANGE NAME =====
  public static final String ORDER_EXCHANGE = "order.exchange";

  // ===== ROUTING KEYS =====
  public static final String ORDER_ROUTING_KEY = "order.created";
  public static final String NOTIFICATION_ROUTING_KEY = "order.notification";

  // ----- Define Queues -----

  @Bean
  public Queue orderQueue() {
    // durable=true means the queue survives RabbitMQ restarts
    return new Queue(ORDER_QUEUE, true);
  }

  @Bean
  public Queue notificationQueue() {
    return new Queue(NOTIFICATION_QUEUE, true);
  }

  // ----- Define Exchange -----

  @Bean
  public TopicExchange orderExchange() {
    // Topic exchange routes messages based on routing key patterns
    return new TopicExchange(ORDER_EXCHANGE);
  }

  // ----- Bind Queues to Exchange -----

  @Bean
  public Binding orderBinding(Queue orderQueue, TopicExchange orderExchange) {
    return BindingBuilder
        .bind(orderQueue)
        .to(orderExchange)
        .with(ORDER_ROUTING_KEY);
  }

  @Bean
  public Binding notificationBinding(Queue notificationQueue, TopicExchange orderExchange) {
    return BindingBuilder
        .bind(notificationQueue)
        .to(orderExchange)
        .with(NOTIFICATION_ROUTING_KEY);
  }

  // ----- Message Converter (Java Object <-> JSON) -----

  @Bean
  public MessageConverter jsonMessageConverter() {
    return new Jackson2JsonMessageConverter();
  }

  // ----- RabbitTemplate (used to SEND messages) -----

  @Bean
  public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
    RabbitTemplate rabbitTemplate = new RabbitTemplate(connectionFactory);
    rabbitTemplate.setMessageConverter(jsonMessageConverter());
    return rabbitTemplate;
  }
}
