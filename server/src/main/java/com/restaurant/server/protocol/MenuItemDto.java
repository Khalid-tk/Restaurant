package com.restaurant.server.protocol;

import com.restaurant.common.MenuItem;

public class MenuItemDto {

    public final String  id;
    public final String  name;
    public final String  category;
    public final double  price;
    public final String  description;
    public final boolean available;
    public final String  imagePath;

    private MenuItemDto(MenuItem item) {
        this.id          = item.getId();
        this.name        = item.getName();
        this.category    = item.getCategory();
        this.price       = item.getPrice();
        this.description = item.getDescription();
        this.available   = item.isAvailable();
        this.imagePath   = item.getImagePath();
    }

    public static MenuItemDto from(MenuItem item) { return new MenuItemDto(item); }
}
