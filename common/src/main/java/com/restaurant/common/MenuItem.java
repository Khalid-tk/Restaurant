package com.restaurant.common;

import java.util.Objects;

public class MenuItem {

    private final String id;
    private final String name;
    private final String category;
    private String description;
    private double price;
    private boolean available;
    private String imagePath;

    public MenuItem(String id, String name, String description,
                    double price, String category) {
        if (id == null || id.isBlank())       throw new IllegalArgumentException("id must not be blank");
        if (name == null || name.isBlank())   throw new IllegalArgumentException("name must not be blank");
        if (category == null || category.isBlank()) throw new IllegalArgumentException("category must not be blank");
        if (price < 0)                        throw new IllegalArgumentException("price must be >= 0");

        this.id          = id.strip();
        this.name        = name.strip();
        this.description = description == null ? "" : description.strip();
        this.price       = price;
        this.category    = category.strip();
        this.available   = true;
    }

    public MenuItem(String id, String name, double price, String category) {
        this(id, name, "", price, category);
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getCategory() {
        return category;
    }

    public String getDescription() {
        return description;
    }

    public double getPrice() {
        return price;
    }

    public boolean isAvailable() {
        return available;
    }

    public String getImagePath() { return imagePath; }
    public void   setImagePath(String imagePath) { this.imagePath = imagePath; }

    public void setDescription(String description) {
        this.description = description == null ? "" : description.strip();
    }

    public void setPrice(double price) {
        if (price < 0) throw new IllegalArgumentException("price must be >= 0");
        this.price = price;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MenuItem other)) return false;
        return id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return String.format("[%s] %s - $%.2f (%s)%s",
                id, name, price, category,
                available ? "" : " [UNAVAILABLE]");
    }
}
