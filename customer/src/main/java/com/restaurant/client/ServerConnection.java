package com.restaurant.client;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import javafx.application.Platform;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

public class ServerConnection {

    public static final String DEFAULT_HOST = "localhost";
    public static final int    DEFAULT_PORT = 9090;

    private static final int CONNECT_TIMEOUT_MS = 4_000;

    public enum State { DISCONNECTED, CONNECTING, CONNECTED, ERROR }

    public record OrderLineItem(String menuItemId, int quantity, String notes) {
        public OrderLineItem(String menuItemId, int quantity) {
            this(menuItemId, quantity, "");
        }
    }

    public record PlaceOrderResult(String orderId, double total) {}

    private final String host;
    private final int    port;
    private final Gson   gson = new Gson();

    private volatile State        state = State.DISCONNECTED;
    private Consumer<State>       stateListener     = s -> {};
    private Consumer<JsonObject>  broadcastListener = m -> {};

    private Socket         socket;
    private PrintWriter    writer;
    private BufferedReader reader;
    private Thread         readerThread;

    private final AtomicInteger            reqCounter   = new AtomicInteger(0);
    private final ConcurrentHashMap<String, Consumer<JsonObject>> pending = new ConcurrentHashMap<>();

    private final ExecutorService writerEx = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "server-writer");
        t.setDaemon(true);
        return t;
    });

    public ServerConnection() { this(DEFAULT_HOST, DEFAULT_PORT); }

    public ServerConnection(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public State getState() { return state; }

    public void setStateListener(Consumer<State> l)          { stateListener     = l != null ? l : s -> {}; }
    public void setBroadcastListener(Consumer<JsonObject> l) { broadcastListener = l != null ? l : m -> {}; }

    
    public void connect() {
        setState(State.CONNECTING);
        writerEx.submit(this::openSocketAndStartReader);
    }

    
    public void send(JsonObject req, Consumer<JsonObject> callback) {
        String id = String.valueOf(reqCounter.incrementAndGet());
        req.addProperty("id", id);
        if (callback != null) pending.put(id, callback);

        writerEx.submit(() -> {
            if (state != State.CONNECTED) {
                if (!openSocketAndStartReader()) {
                    pending.remove(id);
                    if (callback != null)
                        Platform.runLater(() -> callback.accept(errorResponse("Not connected to server")));
                    return;
                }
            }
            writer.println(gson.toJson(req));
        });
    }

    
    public void placeOrder(int tableNumber,
                           java.util.List<OrderLineItem> items,
                           Consumer<PlaceOrderResult> onSuccess,
                           Consumer<String> onError) {
        JsonObject req = new JsonObject();
        req.addProperty("type", "PLACE_ORDER");
        req.addProperty("tableNumber", tableNumber);
        com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
        for (OrderLineItem li : items) {
            JsonObject item = new JsonObject();
            item.addProperty("menuItemId", li.menuItemId());
            item.addProperty("quantity",   li.quantity());
            String n = li.notes() != null ? li.notes().strip() : "";
            if (!n.isEmpty()) item.addProperty("specialInstructions", n);
            arr.add(item);
        }
        req.add("items", arr);

        send(req, resp -> {
            if (resp.has("success") && resp.get("success").getAsBoolean()) {
                JsonObject data = resp.getAsJsonObject("data");
                onSuccess.accept(new PlaceOrderResult(
                    data.get("orderId").getAsString(),
                    data.get("total").getAsDouble()));
            } else {
                String msg = resp.has("error") && !resp.get("error").isJsonNull()
                    ? resp.get("error").getAsString() : "Server error";
                onError.accept(msg);
            }
        });
    }

    
    public void getMenu(Consumer<com.google.gson.JsonArray> onSuccess, Consumer<String> onError) {
        JsonObject req = new JsonObject();
        req.addProperty("type", "GET_MENU");
        send(req, resp -> {
            if (resp.has("success") && resp.get("success").getAsBoolean()) {
                onSuccess.accept(resp.getAsJsonArray("data"));
            } else {
                onError.accept(resp.has("error") ? resp.get("error").getAsString() : "Server error");
            }
        });
    }

    public void disconnect() {
        writerEx.submit(() -> {
            stopReaderThread();
            closeSocket();
            setState(State.DISCONNECTED);
        });
    }

    private boolean openSocketAndStartReader() {
        stopReaderThread();
        closeSocket();
        try {
            socket = new Socket();
            socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
            writer = new PrintWriter(
                new BufferedWriter(new OutputStreamWriter(socket.getOutputStream())), true);
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            setState(State.CONNECTED);
            startReaderThread();
            return true;
        } catch (IOException e) {
            closeSocket();
            setState(State.ERROR);
            return false;
        }
    }

    private void startReaderThread() {
        readerThread = new Thread(this::readLoop, "server-reader");
        readerThread.setDaemon(true);
        readerThread.start();
    }

    private void stopReaderThread() {
        if (readerThread != null) {
            readerThread.interrupt();
            readerThread = null;
        }
    }

    private void readLoop() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                String line = reader.readLine();
                if (line == null) {
                    setState(State.ERROR);
                    break;
                }
                dispatch(line.trim());
            } catch (IOException e) {
                if (!socket.isClosed()) setState(State.ERROR);
                break;
            }
        }
    }

    private void dispatch(String json) {
        if (json.isBlank()) return;
        try {
            JsonObject msg = JsonParser.parseString(json).getAsJsonObject();

            if (msg.has("requestId") && !msg.get("requestId").isJsonNull()) {
                String reqId = msg.get("requestId").getAsString();
                Consumer<JsonObject> cb = pending.remove(reqId);
                if (cb != null) Platform.runLater(() -> cb.accept(msg));

            } else if (msg.has("broadcastType")) {
                Platform.runLater(() -> broadcastListener.accept(msg));
            }
        } catch (Exception e) {
            System.err.println("[ServerConnection] Parse error: " + e.getMessage());
        }
    }

    private void setState(State s) {
        state = s;
        Platform.runLater(() -> stateListener.accept(s));
    }

    private void closeSocket() {
        try { if (reader != null) reader.close(); } catch (IOException ignored) {}
        try { if (writer != null) writer.close(); } catch (Exception  ignored) {}
        try { if (socket != null) socket.close(); } catch (IOException ignored) {}
        reader = null; writer = null; socket = null;
    }

    private static JsonObject errorResponse(String msg) {
        JsonObject j = new JsonObject();
        j.addProperty("success", false);
        j.addProperty("error", msg);
        return j;
    }
}
