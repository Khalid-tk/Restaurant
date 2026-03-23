package com.restaurant.server.protocol;

import com.restaurant.common.Order;
import com.restaurant.common.OrderItem;

import java.time.format.DateTimeFormatter;
import java.util.List;

public class OrderDto {

    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public final String orderId;
    public final int tableNumber;
    public final String customerName;
    public final String status;
    public final String statusDescription;
    public final List<ItemDto> items;
    public final double total;
    public final int totalItemCount;
    public final String notes;
    public final String createdAt;
    public final String updatedAt;

    private OrderDto(Order order) {
        this.orderId           = order.getOrderId();
        this.tableNumber       = order.getTableNumber();
        this.customerName      = order.getCustomerName();
        this.status            = order.getStatus().name();
        this.statusDescription = order.getStatus().getDescription();
        this.items             = order.getItems().stream().map(ItemDto::from).toList();
        this.total             = order.getTotal();
        this.totalItemCount    = order.getTotalItemCount();
        this.notes             = order.getNotes();
        this.createdAt         = order.getCreatedAt().format(FMT);
        this.updatedAt         = order.getUpdatedAt().format(FMT);
    }

    public static OrderDto from(Order order) {
        return new OrderDto(order);
    }

    public static class ItemDto {

        public final String menuItemId;
        public final String menuItemName;
        public final String category;
        public final int quantity;
        public final double unitPrice;
        public final double subtotal;
        public final String specialInstructions;

        private ItemDto(OrderItem item) {
            this.menuItemId           = item.getMenuItem().getId();
            this.menuItemName         = item.getMenuItem().getName();
            this.category             = item.getMenuItem().getCategory();
            this.quantity             = item.getQuantity();
            this.unitPrice            = item.getMenuItem().getPrice();
            this.subtotal             = item.getSubtotal();
            this.specialInstructions  = item.getSpecialInstructions();
        }

        static ItemDto from(OrderItem item) {
            return new ItemDto(item);
        }
    }
}
