package com.restaurant.server.net;

import com.restaurant.server.OrderManager;
import com.restaurant.util.Database;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class RestaurantServer {

    public static final int DEFAULT_PORT = 9090;

    private final int port;
    private final OrderManager orderManager;
    private final ExecutorService threadPool;
    private final AtomicInteger clientCounter = new AtomicInteger(0);

    private volatile boolean running = false;
    private ServerSocket serverSocket;

    public RestaurantServer(int port, OrderManager orderManager) {
        this.port         = port;
        this.orderManager = orderManager;
        this.threadPool   = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "client-handler-" + clientCounter.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    public RestaurantServer(OrderManager orderManager) {
        this(DEFAULT_PORT, orderManager);
    }

    public void start() throws IOException {
        serverSocket = new ServerSocket(port);
        running = true;

        System.out.println("Restaurant Socket Server listening on port " + port + " (line-delimited JSON)");

        while (running) {
            try {
                Socket clientSocket = serverSocket.accept();
                String remoteAddr = clientSocket.getRemoteSocketAddress().toString();
                System.out.printf("[Server] Client connected: %s%n", remoteAddr);
                threadPool.submit(new ClientHandler(clientSocket, orderManager));
            } catch (SocketException e) {
                if (running) {
                    System.err.println("[Server] Accept error: " + e.getMessage());
                }
            }
        }
    }

    public void stop() {
        running = false;
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            System.err.println("[Server] Error closing server socket: " + e.getMessage());
        }

        threadPool.shutdown();
        try {
            if (!threadPool.awaitTermination(10, TimeUnit.SECONDS)) {
                threadPool.shutdownNow();
                System.err.println("[Server] Thread-pool forced shutdown after timeout.");
            }
        } catch (InterruptedException e) {
            threadPool.shutdownNow();
            Thread.currentThread().interrupt();
        }

        System.out.println("[Server] Shutdown complete.");
    }

    public int getPort()        { return port; }
    public boolean isRunning()  { return running; }

    public static void main(String[] args) {
        int port = DEFAULT_PORT;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0].trim());
            } catch (NumberFormatException ignored) {
            }
        }

        OrderManager orderManager = new OrderManager();
        RestaurantServer server   = new RestaurantServer(port, orderManager);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\n[RestaurantServer] Stopping…");
            server.stop();
            Database.closeQuietly();
        }, "shutdown-hook"));

        try {
            server.start();
        } catch (IOException e) {
            System.err.println("[RestaurantServer] Failed to start: " + e.getMessage());
            Database.closeQuietly();
            System.exit(1);
        }
    }
}
