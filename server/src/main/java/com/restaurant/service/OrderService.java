package com.restaurant.service;

import com.restaurant.model.MenuItem;
import com.restaurant.model.Order;
import com.restaurant.model.OrderItem;
import com.restaurant.model.OrderStatus;
import com.restaurant.util.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class OrderService {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public OrderService() {
    }

    public void insertOrder(Order order) throws SQLException {
        Connection c = Database.getConnection();
        boolean prev = c.getAutoCommit();
        c.setAutoCommit(false);
        try {
            try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO ORDERS (id, table_number, status, timestamp, customer_name, notes, updated_at)
                VALUES (?,?,?,?,?,?,?)
                """)) {
                ps.setString(1, order.getOrderId());
                ps.setInt(2, order.getTableNumber());
                ps.setString(3, order.getStatus().name());
                ps.setString(4, order.getCreatedAt().format(TS));
                ps.setString(5, order.getCustomerName());
                ps.setString(6, order.getNotes());
                ps.setString(7, order.getUpdatedAt().format(TS));
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO ORDER_ITEMS (order_id, menu_item_id, quantity, notes) VALUES (?,?,?,?)
                """)) {
                for (OrderItem li : order.getItems()) {
                    ps.setString(1, order.getOrderId());
                    ps.setString(2, li.getMenuItem().getId());
                    ps.setInt(3, li.getQuantity());
                    ps.setString(4, li.getSpecialInstructions());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            c.commit();
        } catch (SQLException e) {
            c.rollback();
            throw e;
        } finally {
            c.setAutoCommit(prev);
        }
    }

    public boolean updateStatus(String orderId, OrderStatus newStatus, LocalDateTime updatedAt) throws SQLException {
        Connection c = Database.getConnection();
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE ORDERS SET status=?, updated_at=? WHERE id=?")) {
            ps.setString(1, newStatus.name());
            ps.setString(2, updatedAt.format(TS));
            ps.setString(3, orderId.strip());
            return ps.executeUpdate() == 1;
        }
    }

    public void loadAllInto(Map<String, Order> target) throws SQLException {
        target.clear();
        Connection c = Database.getConnection();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id, table_number, status, timestamp, customer_name, notes, updated_at FROM ORDERS ORDER BY timestamp");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String id = rs.getString("id");
                Order o = new Order(
                        id,
                        rs.getInt("table_number"),
                        rs.getString("customer_name"),
                        LocalDateTime.parse(rs.getString("timestamp"), TS),
                        LocalDateTime.parse(rs.getString("updated_at"), TS),
                        OrderStatus.valueOf(rs.getString("status")),
                        rs.getString("notes"));
                loadLineItems(c, o);
                target.put(id, o);
            }
        }
    }

    private void loadLineItems(Connection c, Order order) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
            SELECT oi.quantity, oi.notes, m.id, m.name, m.description, m.price, m.category, m.available, m.image
            FROM ORDER_ITEMS oi
            JOIN MENU_ITEMS m ON m.id = oi.menu_item_id
            WHERE oi.order_id = ?
            """)) {
            ps.setString(1, order.getOrderId());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    MenuItem m = new MenuItem(
                            rs.getString("id"),
                            rs.getString("name"),
                            rs.getString("description"),
                            rs.getDouble("price"),
                            rs.getString("category"));
                    m.setAvailable(rs.getInt("available") != 0);
                    String img = rs.getString("image");
                    if (img != null && !img.isBlank()) m.setImagePath(img);
                    order.addItem(m, rs.getInt("quantity"), rs.getString("notes"));
                }
            }
        }
    }

    public AnalyticsSnapshot analyticsToday() throws SQLException {
        String dayPrefix = LocalDate.now().toString();

        int totalOrders = 0;
        double revenue = 0;
        Connection c = Database.getConnection();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COUNT(*) FROM ORDERS WHERE substr(timestamp,1,10) = ?")) {
            ps.setString(1, dayPrefix);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) totalOrders = rs.getInt(1);
            }
        }
        try (PreparedStatement ps = c.prepareStatement("""
            SELECT COALESCE(SUM(oi.quantity * m.price), 0)
            FROM ORDER_ITEMS oi
            JOIN MENU_ITEMS m ON m.id = oi.menu_item_id
            JOIN ORDERS o ON o.id = oi.order_id
            WHERE substr(o.timestamp,1,10) = ?
            """)) {
            ps.setString(1, dayPrefix);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) revenue = rs.getDouble(1);
            }
        }

        List<PopularRow> popular = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("""
            SELECT m.name, SUM(oi.quantity) AS units
            FROM ORDER_ITEMS oi
            JOIN MENU_ITEMS m ON m.id = oi.menu_item_id
            JOIN ORDERS o ON o.id = oi.order_id
            WHERE substr(o.timestamp,1,10) = ?
            GROUP BY m.id, m.name
            ORDER BY units DESC
            LIMIT 12
            """)) {
            ps.setString(1, dayPrefix);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    popular.add(new PopularRow(rs.getString("name"), rs.getInt("units")));
                }
            }
        }

        return new AnalyticsSnapshot(totalOrders, revenue, popular);
    }

    public record AnalyticsSnapshot(int totalOrdersToday, double revenueToday, List<PopularRow> popularItems) {}

    public record PopularRow(String name, int quantitySold) {}

    public Map<String, Double> revenueByDayLast(int days) throws SQLException {
        Map<String, Double> map = new LinkedHashMap<>();
        Connection c = Database.getConnection();
        try (PreparedStatement ps = c.prepareStatement("""
            SELECT substr(o.timestamp,1,10) AS d,
                   COALESCE(SUM(oi.quantity * m.price), 0) AS rev
            FROM ORDERS o
            JOIN ORDER_ITEMS oi ON oi.order_id = o.id
            JOIN MENU_ITEMS m ON m.id = oi.menu_item_id
            GROUP BY d
            ORDER BY d DESC
            LIMIT ?
            """)) {
            ps.setInt(1, days);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    map.put(rs.getString("d"), rs.getDouble("rev"));
                }
            }
        }
        return map;
    }
}
