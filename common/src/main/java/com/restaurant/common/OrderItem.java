package com.restaurant.common;

import java.util.Objects;

public class OrderItem {

    private final MenuItem menuItem;
    private int quantity;
    private String specialInstructions;

    public OrderItem(MenuItem menuItem, int quantity, String specialInstructions) {
        if (menuItem == null) throw new IllegalArgumentException("menuItem must not be null");
        if (quantity < 1)    throw new IllegalArgumentException("quantity must be >= 1");

        this.menuItem             = menuItem;
        this.quantity             = quantity;
        this.specialInstructions  = specialInstructions == null ? "" : specialInstructions.strip();
    }

    public OrderItem(MenuItem menuItem, int quantity) {
        this(menuItem, quantity, "");
    }

    public double getSubtotal() {
        return menuItem.getPrice() * quantity;
    }

    public MenuItem getMenuItem() {
        return menuItem;
    }

    public int getQuantity() {
        return quantity;
    }

    public String getSpecialInstructions() {
        return specialInstructions;
    }

    public void setQuantity(int quantity) {
        if (quantity < 1) throw new IllegalArgumentException("quantity must be >= 1");
        this.quantity = quantity;
    }

    public void setSpecialInstructions(String specialInstructions) {
        this.specialInstructions = specialInstructions == null ? "" : specialInstructions.strip();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof OrderItem other)) return false;
        return quantity == other.quantity
                && menuItem.equals(other.menuItem)
                && specialInstructions.equals(other.specialInstructions);
    }

    @Override
    public int hashCode() {
        return Objects.hash(menuItem, quantity, specialInstructions);
    }

    @Override
    public String toString() {
        String base = String.format("%dx %s = $%.2f",
                quantity, menuItem.getName(), getSubtotal());
        return specialInstructions.isEmpty()
                ? base
                : base + " [" + specialInstructions + "]";
    }
}
