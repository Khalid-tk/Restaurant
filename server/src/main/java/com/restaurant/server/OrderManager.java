package com.restaurant.server;

import com.restaurant.model.MenuItem;
import com.restaurant.model.Order;
import com.restaurant.model.OrderStatus;
import com.restaurant.service.MenuService;
import com.restaurant.service.OrderService;
import com.restaurant.util.Database;

import java.io.PrintWriter;
import java.sql.SQLException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Coordinates menu and order state, SQLite persistence, and broadcast subscribers.
 */
public class OrderManager {

    private final MenuService menuService = new MenuService();
    private final OrderService orderService = new OrderService();

    private final Map<String, Order> orders = Collections.synchronizedMap(new LinkedHashMap<>());
    private final Set<PrintWriter> subscribers = ConcurrentHashMap.newKeySet();

    public OrderManager() {
        try {
            Database.getConnection();
            if (menuService.isEmpty()) {
                seedMenu();
            }
            orderService.loadAllInto(orders);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to initialize database", e);
        }
    }

    private void seedMenu() throws SQLException {
        addSeed("B1", "Classic Burger", "Mains", 9.99, "Beef patty, lettuce, tomato & house pickles");
        addSeed("B2", "Cheeseburger", "Mains", 11.49, "Double beef patty with aged cheddar");
        addSeed("P1", "Margherita Pizza", "Mains", 12.99, "San Marzano tomato, mozzarella & fresh basil");
        addSeed("P2", "Pepperoni Pizza", "Mains", 14.99, "Classic tomato, mozzarella & sliced pepperoni");
        addSeed("S1", "Caesar Salad", "Starters", 7.49, "Romaine, croutons, parmesan & Caesar dressing");
        addSeed("S2", "Tomato Basil Soup", "Starters", 5.99, "Roasted tomato cream with herb croutons");
        addSeed("D1", "Chocolate Lava Cake", "Desserts", 5.49, "Warm dark chocolate cake & vanilla ice cream");
        addSeed("D2", "Classic Ice Cream", "Desserts", 3.99, "Three scoops, your choice of flavour");
        addSeed("DR1", "Cola", "Drinks", 2.49, "330 ml chilled can");
        addSeed("DR2", "Fresh Orange Juice", "Drinks", 2.99, "Freshly squeezed, 250 ml");
    }

    private void addSeed(String id, String name, String cat, double price, String desc) throws SQLException {
        menuService.insert(new MenuItem(id, name, desc, price, cat));
    }

    public List<MenuItem> getMenu() {
        try {
            return menuService.loadAll();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Optional<MenuItem> findMenuItemById(String id) {
        try {
            return menuService.findById(id);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void addMenuItem(MenuItem item) {
        try {
            menuService.insert(item);
            System.out.printf("[OrderManager] Menu item added: %s%n", item.getId());
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public boolean setItemAvailability(String id, boolean available) {
        try {
            boolean ok = menuService.setAvailability(id, available);
            if (ok) System.out.printf("[OrderManager] %s → %s%n", id, available ? "available" : "unavailable");
            return ok;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public boolean replaceMenuItem(String id, String newName, Double newPrice,
                                   String newDesc, String newCat) {
        try {
            boolean ok = menuService.updateFields(id, newName, newPrice, newDesc, newCat);
            if (ok) System.out.printf("[OrderManager] Updated item %s%n", id);
            return ok;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * @return null if the item was removed, otherwise an error message for the client
     */
    public String removeMenuItem(String id) {
        try {
            if (id == null || id.isBlank()) return "Missing item id";
            if (menuService.findById(id).isEmpty()) return "Item not found";
            if (menuService.countOrderLineReferences(id) > 0)
                return "Item appears in past orders; mark unavailable instead of deleting.";
            if (!menuService.deleteById(id)) return "Could not delete item";
            System.out.printf("[OrderManager] Deleted menu item %s%n", id);
            return null;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void registerOrder(Order order) {
        try {
            orderService.insertOrder(order);
            orders.put(order.getOrderId(), order);
            System.out.printf("[OrderManager] Registered %s%n", order);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public boolean updateStatus(String orderId, OrderStatus newStatus) {
        Order order = orders.get(orderId);
        if (order == null) return false;
        order.setStatus(newStatus);
        try {
            orderService.updateStatus(orderId, newStatus, order.getUpdatedAt());
            System.out.printf("[OrderManager] Order %s → %s%n", orderId, newStatus);
            return true;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public List<Order> getOrdersByStatus(OrderStatus status) {
        synchronized (orders) {
            return orders.values().stream().filter(o -> o.getStatus() == status).toList();
        }
    }

    public Map<String, Order> getAllOrders() {
        synchronized (orders) {
            return Map.copyOf(orders);
        }
    }

    public OrderService.AnalyticsSnapshot getAnalyticsToday() {
        try {
            return orderService.analyticsToday();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Map<String, Double> getRevenueByDay(int days) {
        try {
            return orderService.revenueByDayLast(days);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void subscribe(PrintWriter writer) {
        subscribers.add(writer);
    }

    public void unsubscribe(PrintWriter writer) {
        subscribers.remove(writer);
    }

    public void broadcast(String jsonLine) {
        subscribers.forEach(w -> w.println(jsonLine));
    }
}
