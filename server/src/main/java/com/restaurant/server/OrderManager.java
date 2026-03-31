package com.restaurant.server;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonNull;
import com.restaurant.common.MenuItem;
import com.restaurant.common.Order;
import com.restaurant.common.OrderStatus;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class OrderManager {

    private static final Gson gson = new Gson();
    private static final String DATA_DIR = "server-data";
    private static final String MENU_FILE = "menu.json";

    private final Map<String, Order>  orders = Collections.synchronizedMap(new LinkedHashMap<>());
    private final List<MenuItem>      menu   = Collections.synchronizedList(new ArrayList<>());
    private final Set<PrintWriter>    subscribers = ConcurrentHashMap.newKeySet();

    public OrderManager() {
        if (!loadMenuFromDisk()) {
            seedMenu();
            saveMenuToDisk();
        }
    }

    private void seedMenu() {
        add("B1",  "Classic Burger",      "Mains",    9.99,  "Beef patty, lettuce, tomato & house pickles");
        add("B2",  "Cheeseburger",         "Mains",   11.49, "Double beef patty with aged cheddar");
        add("P1",  "Margherita Pizza",     "Mains",   12.99, "San Marzano tomato, mozzarella & fresh basil");
        add("P2",  "Pepperoni Pizza",      "Mains",   14.99, "Classic tomato, mozzarella & sliced pepperoni");
        add("S1",  "Caesar Salad",         "Starters", 7.49, "Romaine, croutons, parmesan & Caesar dressing");
        add("S2",  "Tomato Basil Soup",    "Starters", 5.99, "Roasted tomato cream with herb croutons");
        add("D1",  "Chocolate Lava Cake",  "Desserts", 5.49, "Warm dark chocolate cake & vanilla ice cream");
        add("D2",  "Classic Ice Cream",    "Desserts", 3.99, "Three scoops, your choice of flavour");
        add("DR1", "Cola",                 "Drinks",   2.49, "330 ml chilled can");
        add("DR2", "Fresh Orange Juice",   "Drinks",   2.99, "Freshly squeezed, 250 ml");
    }

    private void add(String id, String name, String cat, double price, String desc) {
        menu.add(new MenuItem(id, name, desc, price, cat));
    }

    public List<MenuItem> getMenu() { return List.copyOf(menu); }

    public Optional<MenuItem> findMenuItemById(String id) {
        if (id == null) return Optional.empty();
        return menu.stream().filter(m -> m.getId().equalsIgnoreCase(id)).findFirst();
    }

    public void addMenuItem(MenuItem item) {
        menu.add(item);
        System.out.printf("[OrderManager] Menu item added: %s%n", item.getId());
        saveMenuToDisk();
    }

    public boolean setItemAvailability(String id, boolean available) {
        Optional<MenuItem> found = findMenuItemById(id);
        found.ifPresent(m -> {
            m.setAvailable(available);
            System.out.printf("[OrderManager] %s → %s%n", id, available ? "available" : "unavailable");
        });
        if (found.isPresent()) saveMenuToDisk();
        return found.isPresent();
    }

    public boolean replaceMenuItem(String id, String newName, Double newPrice,
                                   String newDesc, String newCat) {
        synchronized (menu) {
            for (int i = 0; i < menu.size(); i++) {
                MenuItem old = menu.get(i);
                if (old.getId().equalsIgnoreCase(id)) {
                    MenuItem updated = new MenuItem(
                        id,
                        (newName != null && !newName.isBlank()) ? newName : old.getName(),
                        (newDesc  != null)                      ? newDesc  : old.getDescription(),
                        (newPrice != null && newPrice >= 0)     ? newPrice : old.getPrice(),
                        (newCat  != null && !newCat.isBlank())  ? newCat   : old.getCategory()
                    );
                    updated.setAvailable(old.isAvailable());
                    if (old.getImagePath() != null) updated.setImagePath(old.getImagePath());
                    menu.set(i, updated);
                    System.out.printf("[OrderManager] Updated item %s → %s $%.2f%n",
                            id, updated.getName(), updated.getPrice());
                    saveMenuToDisk();
                    return true;
                }
            }
        }
        return false;
    }

    public void registerOrder(Order order) {
        orders.put(order.getOrderId(), order);
        System.out.printf("[OrderManager] Registered %s%n", order);
    }

    public boolean updateStatus(String orderId, OrderStatus newStatus) {
        Order order = orders.get(orderId);
        if (order == null) return false;
        order.setStatus(newStatus);
        System.out.printf("[OrderManager] Order %s → %s%n", orderId, newStatus);
        return true;
    }

    public List<Order> getOrdersByStatus(OrderStatus status) {
        synchronized (orders) {
            return orders.values().stream().filter(o -> o.getStatus() == status).toList();
        }
    }

    public Map<String, Order> getAllOrders() {
        synchronized (orders) { return Map.copyOf(orders); }
    }

    public void subscribe(PrintWriter writer)   { subscribers.add(writer); }
    public void unsubscribe(PrintWriter writer) { subscribers.remove(writer); }

    public void broadcast(String jsonLine) {
        subscribers.forEach(w -> w.println(jsonLine));
    }

    private boolean loadMenuFromDisk() {
        Path dir = Path.of(System.getProperty("user.dir"), DATA_DIR);
        Path file = dir.resolve(MENU_FILE);
        if (!Files.exists(file)) return false;

        try {
            String json = Files.readString(file, StandardCharsets.UTF_8);
            if (json.isBlank()) return false;

            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonArray arr = root.getAsJsonArray("menu");
            if (arr == null || arr.isEmpty()) return false;

            menu.clear();
            for (JsonElement el : arr) {
                JsonObject o = el.getAsJsonObject();
                String id = o.has("id") ? o.get("id").getAsString() : null;
                String name = o.has("name") ? o.get("name").getAsString() : null;
                String category = o.has("category") ? o.get("category").getAsString() : null;
                String description = o.has("description") && !o.get("description").isJsonNull()
                        ? o.get("description").getAsString() : "";
                double price = o.has("price") ? o.get("price").getAsDouble() : 0.0;

                MenuItem item = new MenuItem(id, name, description, price, category);

                boolean available = true;
                if (o.has("available") && !o.get("available").isJsonNull()) {
                    available = o.get("available").getAsBoolean();
                }
                item.setAvailable(available);

                String imagePath = null;
                if (o.has("imagePath") && !o.get("imagePath").isJsonNull()) {
                    imagePath = o.get("imagePath").getAsString();
                }
                if (imagePath != null && !imagePath.isBlank()) item.setImagePath(imagePath);

                menu.add(item);
            }
            System.out.printf("[OrderManager] Loaded %d menu items from disk%n", menu.size());
            return !menu.isEmpty();
        } catch (Exception e) {
            System.err.println("[OrderManager] Failed to load menu from disk; falling back to defaults: " + e.getMessage());
            return false;
        }
    }

    private void saveMenuToDisk() {
        Path dir = Path.of(System.getProperty("user.dir"), DATA_DIR);
        Path file = dir.resolve(MENU_FILE);

        try {
            Files.createDirectories(dir);

            JsonArray arr = new JsonArray();
            synchronized (menu) {
                for (MenuItem m : menu) {
                    JsonObject o = new JsonObject();
                    o.addProperty("id", m.getId());
                    o.addProperty("name", m.getName());
                    o.addProperty("category", m.getCategory());
                    o.addProperty("price", m.getPrice());
                    o.addProperty("description", m.getDescription());
                    o.addProperty("available", m.isAvailable());
                    String imagePath = m.getImagePath();
                    if (imagePath != null) {
                        o.addProperty("imagePath", imagePath);
                    } else {
                        o.add("imagePath", JsonNull.INSTANCE);
                    }
                    arr.add(o);
                }
            }
            JsonObject root = new JsonObject();
            root.add("menu", arr);
            Files.writeString(file, gson.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[OrderManager] Failed to save menu to disk: " + e.getMessage());
        }
    }
}
