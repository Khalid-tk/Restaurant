package com.restaurant.service;

import com.restaurant.model.MenuItem;
import com.restaurant.util.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class MenuService {

    public List<MenuItem> loadAll() throws SQLException {
        Connection c = Database.getConnection();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id, name, description, price, image, category, available FROM MENU_ITEMS ORDER BY category, name");
             ResultSet rs = ps.executeQuery()) {
            List<MenuItem> list = new ArrayList<>();
            while (rs.next()) {
                list.add(rowToItem(rs));
            }
            return list;
        }
    }

    public boolean isEmpty() throws SQLException {
        Connection c = Database.getConnection();
        try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM MENU_ITEMS");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() && rs.getInt(1) == 0;
        }
    }

    public Optional<MenuItem> findById(String id) throws SQLException {
        if (id == null || id.isBlank()) return Optional.empty();
        Connection c = Database.getConnection();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id, name, description, price, image, category, available FROM MENU_ITEMS WHERE id = ?")) {
            ps.setString(1, id.strip());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(rowToItem(rs));
            }
        }
    }

    public void insert(MenuItem item) throws SQLException {
        Connection c = Database.getConnection();
        try (PreparedStatement ps = c.prepareStatement("""
            INSERT INTO MENU_ITEMS (id, name, description, price, image, category, available)
            VALUES (?,?,?,?,?,?,?)
            """)) {
            ps.setString(1, item.getId());
            ps.setString(2, item.getName());
            ps.setString(3, item.getDescription());
            ps.setDouble(4, item.getPrice());
            ps.setString(5, item.getImagePath());
            ps.setString(6, item.getCategory());
            ps.setInt(7, item.isAvailable() ? 1 : 0);
            ps.executeUpdate();
        }
    }

    public boolean updateFields(String id, String newName, Double newPrice, String newDesc, String newCat) throws SQLException {
        Optional<MenuItem> cur = findById(id);
        if (cur.isEmpty()) return false;
        MenuItem old = cur.get();
        String name = (newName != null && !newName.isBlank()) ? newName.strip() : old.getName();
        double price = (newPrice != null && newPrice >= 0) ? newPrice : old.getPrice();
        String desc = newDesc != null ? newDesc.strip() : old.getDescription();
        String cat = (newCat != null && !newCat.isBlank()) ? newCat.strip() : old.getCategory();

        Connection c = Database.getConnection();
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE MENU_ITEMS SET name=?, description=?, price=?, category=? WHERE id=?")) {
            ps.setString(1, name);
            ps.setString(2, desc);
            ps.setDouble(3, price);
            ps.setString(4, cat);
            ps.setString(5, id.strip());
            return ps.executeUpdate() == 1;
        }
    }

    public boolean setAvailability(String id, boolean available) throws SQLException {
        Connection c = Database.getConnection();
        try (PreparedStatement ps = c.prepareStatement("UPDATE MENU_ITEMS SET available=? WHERE id=?")) {
            ps.setInt(1, available ? 1 : 0);
            ps.setString(2, id.strip());
            return ps.executeUpdate() == 1;
        }
    }

    public boolean setImagePath(String id, String imagePath) throws SQLException {
        Connection c = Database.getConnection();
        try (PreparedStatement ps = c.prepareStatement("UPDATE MENU_ITEMS SET image=? WHERE id=?")) {
            ps.setString(1, imagePath);
            ps.setString(2, id.strip());
            return ps.executeUpdate() == 1;
        }
    }

    public boolean deleteById(String id) throws SQLException {
        if (countOrderLineReferences(id) > 0) return false;
        Connection c = Database.getConnection();
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM MENU_ITEMS WHERE id=?")) {
            ps.setString(1, id.strip());
            return ps.executeUpdate() == 1;
        }
    }

    public int countOrderLineReferences(String menuItemId) throws SQLException {
        Connection c = Database.getConnection();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COUNT(*) FROM ORDER_ITEMS WHERE menu_item_id=?")) {
            ps.setString(1, menuItemId.strip());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private static MenuItem rowToItem(ResultSet rs) throws SQLException {
        MenuItem m = new MenuItem(
                rs.getString("id"),
                rs.getString("name"),
                rs.getString("description"),
                rs.getDouble("price"),
                rs.getString("category"));
        m.setAvailable(rs.getInt("available") != 0);
        String img = rs.getString("image");
        if (img != null && !img.isBlank()) m.setImagePath(img);
        return m;
    }
}
