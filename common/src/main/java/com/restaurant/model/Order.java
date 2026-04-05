package com.restaurant.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class Order {

    private static final DateTimeFormatter DISPLAY_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final String orderId;
    private final int tableNumber;
    private String customerName;
    private final List<OrderItem> items;
    private OrderStatus status;
    private final LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String notes;

    public Order(int tableNumber, String customerName) {
        if (tableNumber < 1) throw new IllegalArgumentException("tableNumber must be >= 1");

        this.orderId      = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        this.tableNumber  = tableNumber;
        this.customerName = customerName == null ? "" : customerName.strip();
        this.items        = new ArrayList<>();
        this.status       = OrderStatus.RECEIVED;
        this.createdAt    = LocalDateTime.now();
        this.updatedAt    = this.createdAt;
    }

    public Order(int tableNumber) {
        this(tableNumber, "");
    }

    public Order(String orderId, int tableNumber, String customerName) {
        this(orderId, tableNumber, customerName, LocalDateTime.now(), LocalDateTime.now(),
                OrderStatus.RECEIVED, "");
    }

    /**
     * Restores an order from SQLite. Line items must be added with {@link #addItem(MenuItem, int, String)} after construction.
     */
    public Order(String orderId, int tableNumber, String customerName,
                 LocalDateTime createdAt, LocalDateTime updatedAt,
                 OrderStatus status, String notes) {
        if (tableNumber < 1) throw new IllegalArgumentException("tableNumber must be >= 1");
        if (orderId == null || orderId.isBlank())
            throw new IllegalArgumentException("orderId must not be blank");
        this.orderId      = orderId.strip();
        this.tableNumber  = tableNumber;
        this.customerName = customerName == null ? "" : customerName.strip();
        this.items        = new ArrayList<>();
        this.createdAt    = createdAt != null ? createdAt : LocalDateTime.now();
        this.updatedAt    = updatedAt != null ? updatedAt : this.createdAt;
        this.status       = status != null ? status : OrderStatus.RECEIVED;
        this.notes        = notes == null ? "" : notes.strip();
    }

    public void addItem(MenuItem menuItem) {
        addItem(menuItem, 1, "");
    }

    public void addItem(MenuItem menuItem, int quantity) {
        addItem(menuItem, quantity, "");
    }

    public void addItem(MenuItem menuItem, int quantity, String specialInstructions) {
        items.add(new OrderItem(menuItem, quantity, specialInstructions));
    }

    public void addItem(OrderItem orderItem) {
        if (orderItem == null) throw new IllegalArgumentException("orderItem must not be null");
        items.add(orderItem);
    }

    public boolean removeItem(OrderItem orderItem) {
        return items.remove(orderItem);
    }

    public double getTotal() {
        return items.stream().mapToDouble(OrderItem::getSubtotal).sum();
    }

    public int getTotalItemCount() {
        return items.stream().mapToInt(OrderItem::getQuantity).sum();
    }

    public String getOrderId() {
        return orderId;
    }

    public int getTableNumber() {
        return tableNumber;
    }

    public String getCustomerName() {
        return customerName;
    }

    public List<OrderItem> getItems() {
        return Collections.unmodifiableList(items);
    }

    public OrderStatus getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public String getNotes() {
        return notes == null ? "" : notes;
    }

    public void setStatus(OrderStatus status) {
        if (status == null) throw new IllegalArgumentException("status must not be null");
        this.status    = status;
        this.updatedAt = LocalDateTime.now();
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName == null ? "" : customerName.strip();
    }

    public void setNotes(String notes) {
        this.notes = notes == null ? "" : notes.strip();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Order other)) return false;
        return orderId.equals(other.orderId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(orderId);
    }

    @Override
    public String toString() {
        return String.format("Order[%s] Table %d | %d unit(s) | $%.2f | %s | %s",
                orderId,
                tableNumber,
                getTotalItemCount(),
                getTotal(),
                status,
                createdAt.format(DISPLAY_FMT));
    }
}
