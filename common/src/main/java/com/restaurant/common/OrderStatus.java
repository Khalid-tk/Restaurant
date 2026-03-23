package com.restaurant.common;

public enum OrderStatus {

    RECEIVED  ("Received",   "Order received — waiting for kitchen"),
    PREPARING ("Preparing",  "Kitchen is actively preparing this order"),
    READY     ("Ready",      "Order is ready — waiting for delivery"),
    COMPLETED ("Completed",  "Order delivered and completed"),
    CANCELLED ("Cancelled",  "Order was cancelled");

    private final String displayName;
    private final String description;

    OrderStatus(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    public String getDisplayName() { return displayName; }
    public String getDescription() { return description; }

    @Override
    public String toString() { return displayName; }
}
