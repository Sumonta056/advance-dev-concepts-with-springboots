package com.demo.rabbitmqdemo.model;

import java.io.Serializable;
import java.time.LocalDateTime;

public class OrderMessage implements Serializable {

  private String orderId;
  private String customerName;
  private String product;
  private int quantity;
  private double totalPrice;
  private String status;
  private LocalDateTime orderDate;

  public OrderMessage() {
  }

  public OrderMessage(String orderId, String customerName, String product,
      int quantity, double totalPrice) {
    this.orderId = orderId;
    this.customerName = customerName;
    this.product = product;
    this.quantity = quantity;
    this.totalPrice = totalPrice;
    this.status = "CREATED";
    this.orderDate = LocalDateTime.now();
  }

  // Getters and Setters

  public String getOrderId() {
    return orderId;
  }

  public void setOrderId(String orderId) {
    this.orderId = orderId;
  }

  public String getCustomerName() {
    return customerName;
  }

  public void setCustomerName(String customerName) {
    this.customerName = customerName;
  }

  public String getProduct() {
    return product;
  }

  public void setProduct(String product) {
    this.product = product;
  }

  public int getQuantity() {
    return quantity;
  }

  public void setQuantity(int quantity) {
    this.quantity = quantity;
  }

  public double getTotalPrice() {
    return totalPrice;
  }

  public void setTotalPrice(double totalPrice) {
    this.totalPrice = totalPrice;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public LocalDateTime getOrderDate() {
    return orderDate;
  }

  public void setOrderDate(LocalDateTime orderDate) {
    this.orderDate = orderDate;
  }

  @Override
  public String toString() {
    return "OrderMessage{" +
        "orderId='" + orderId + '\'' +
        ", customerName='" + customerName + '\'' +
        ", product='" + product + '\'' +
        ", quantity=" + quantity +
        ", totalPrice=" + totalPrice +
        ", status='" + status + '\'' +
        ", orderDate=" + orderDate +
        '}';
  }
}
