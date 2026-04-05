package com.restaurant.util;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * SQLite connection and schema for MENU_ITEMS, ORDERS, and ORDER_ITEMS.
 */
public final class Database {

    private static final String DATA_DIR = "server-data";
    private static final String DB_NAME  = "restaurant.db";

    private static volatile Connection connection;

    private Database() {}

    public static Path databasePath() {
        return Path.of(System.getProperty("user.dir"), DATA_DIR).resolve(DB_NAME);
    }

    public static synchronized Connection getConnection() throws SQLException {
        if (connection != null && !connection.isClosed()) {
            return connection;
        }
        try {
            Files.createDirectories(Path.of(System.getProperty("user.dir"), DATA_DIR));
        } catch (Exception e) {
            throw new SQLException("Cannot create data directory", e);
        }
        String url = "jdbc:sqlite:" + databasePath().toAbsolutePath();
        connection = DriverManager.getConnection(url);
        try (Statement st = connection.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON");
        }
        initSchema(connection);
        return connection;
    }

    private static void initSchema(Connection c) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS MENU_ITEMS (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    description TEXT NOT NULL DEFAULT '',
                    price REAL NOT NULL,
                    image TEXT,
                    category TEXT NOT NULL DEFAULT 'Mains',
                    available INTEGER NOT NULL DEFAULT 1
                )
                """);
            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS ORDERS (
                    id TEXT PRIMARY KEY,
                    table_number INTEGER NOT NULL,
                    status TEXT NOT NULL,
                    timestamp TEXT NOT NULL,
                    customer_name TEXT NOT NULL DEFAULT '',
                    notes TEXT NOT NULL DEFAULT '',
                    updated_at TEXT NOT NULL
                )
                """);
            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS ORDER_ITEMS (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    order_id TEXT NOT NULL,
                    menu_item_id TEXT NOT NULL,
                    quantity INTEGER NOT NULL,
                    notes TEXT NOT NULL DEFAULT '',
                    FOREIGN KEY (order_id) REFERENCES ORDERS(id) ON DELETE CASCADE,
                    FOREIGN KEY (menu_item_id) REFERENCES MENU_ITEMS(id) ON DELETE RESTRICT
                )
                """);
            st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_order_items_order ON ORDER_ITEMS(order_id)");
            st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_orders_status ON ORDERS(status)");
        }
    }

    public static synchronized void closeQuietly() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
            }
            connection = null;
        }
    }
}
