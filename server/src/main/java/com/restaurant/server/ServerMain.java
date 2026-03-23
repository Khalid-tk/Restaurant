package com.restaurant.server;

import com.restaurant.server.net.RestaurantServer;

import java.io.IOException;

public class ServerMain {

    public static void main(String[] args) {
        OrderManager orderManager = new OrderManager();
        RestaurantServer server   = new RestaurantServer(RestaurantServer.DEFAULT_PORT, orderManager);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\n[ServerMain] Stopping server...");
            server.stop();
        }, "shutdown-hook"));

        try {
            server.start();
        } catch (IOException e) {
            System.err.println("[ServerMain] Failed to start server: " + e.getMessage());
            System.exit(1);
        }
    }
}
