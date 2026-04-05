package com.restaurant.kitchen;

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

public class KitchenServerConnection {

    public enum State { DISCONNECTED, CONNECTING, CONNECTED, ERROR }

    private static final int CONNECT_TIMEOUT_MS = 4_000;

    private final Gson gson = new Gson();
    private volatile State state = State.DISCONNECTED;

    private Consumer<State>      stateListener     = s -> {};
    private Consumer<JsonObject> broadcastListener = m -> {};

    private Socket         socket;
    private PrintWriter    writer;
    private BufferedReader reader;
    private Thread         readerThread;

    private final AtomicInteger seq = new AtomicInteger(0);
    private final ConcurrentHashMap<String, Consumer<JsonObject>> pending = new ConcurrentHashMap<>();

    private final ExecutorService writerEx = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "kitchen-writer"); t.setDaemon(true); return t;
    });

    public State getState() { return state; }
    public void setStateListener(Consumer<State> l)          { stateListener     = l != null ? l : s -> {}; }
    public void setBroadcastListener(Consumer<JsonObject> l) { broadcastListener = l != null ? l : m -> {}; }

    public void connect() {
        setState(State.CONNECTING);
        writerEx.submit(this::openAndStartReader);
    }

    public void send(JsonObject req, Consumer<JsonObject> callback) {
        String id = String.valueOf(seq.incrementAndGet());
        req.addProperty("id", id);
        if (callback != null) pending.put(id, callback);
        writerEx.submit(() -> {
            if (state != State.CONNECTED && !openAndStartReader()) {
                pending.remove(id);
                return;
            }
            writer.println(gson.toJson(req));
        });
    }

    public void updateOrderStatus(String orderId, String status) {
        JsonObject req = new JsonObject();
        req.addProperty("type", "UPDATE_ORDER_STATUS");
        req.addProperty("orderId", orderId);
        req.addProperty("status", status);
        send(req, null);
    }

    public void requestOrders(java.util.function.Consumer<JsonObject> callback) {
        JsonObject req = new JsonObject();
        req.addProperty("type", "GET_ORDERS");
        send(req, callback);
    }

    public void disconnect() {
        writerEx.submit(() -> { stopReader(); closeSocket(); setState(State.DISCONNECTED); });
    }

    private boolean openAndStartReader() {
        stopReader(); closeSocket();
        try {
            socket = new Socket();
            socket.connect(new InetSocketAddress("localhost", 9090), CONNECT_TIMEOUT_MS);
            writer = new PrintWriter(new BufferedWriter(new OutputStreamWriter(socket.getOutputStream())), true);
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            setState(State.CONNECTED);
            startReader();
            return true;
        } catch (IOException e) { closeSocket(); setState(State.ERROR); return false; }
    }

    private void startReader() {
        readerThread = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    String line = reader.readLine();
                    if (line == null) { setState(State.ERROR); break; }
                    dispatch(line.trim());
                } catch (IOException e) {
                    if (!socket.isClosed()) setState(State.ERROR);
                    break;
                }
            }
        }, "kitchen-reader");
        readerThread.setDaemon(true);
        readerThread.start();
    }

    private void dispatch(String json) {
        if (json.isBlank()) return;
        try {
            JsonObject msg = JsonParser.parseString(json).getAsJsonObject();
            if (msg.has("requestId") && !msg.get("requestId").isJsonNull()) {
                String id = msg.get("requestId").getAsString();
                Consumer<JsonObject> cb = pending.remove(id);
                if (cb != null) Platform.runLater(() -> cb.accept(msg));
            } else if (msg.has("broadcastType")) {
                Platform.runLater(() -> broadcastListener.accept(msg));
            }
        } catch (Exception ignored) {}
    }

    private void setState(State s) { state = s; Platform.runLater(() -> stateListener.accept(s)); }
    private void stopReader() { if (readerThread != null) { readerThread.interrupt(); readerThread = null; } }
    private void closeSocket() {
        try { if (reader != null) reader.close(); } catch (IOException ignored) {}
        try { if (writer != null) writer.close(); } catch (Exception  ignored) {}
        try { if (socket != null) socket.close(); } catch (IOException ignored) {}
        reader = null; writer = null; socket = null;
    }
}
