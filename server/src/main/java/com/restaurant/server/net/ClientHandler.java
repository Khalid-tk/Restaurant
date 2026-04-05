package com.restaurant.server.net;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.restaurant.model.MenuItem;
import com.restaurant.model.Order;
import com.restaurant.model.OrderStatus;
import com.restaurant.server.OrderManager;
import com.restaurant.server.protocol.MenuItemDto;
import com.restaurant.server.protocol.OrderDto;
import com.restaurant.server.protocol.Request;
import com.restaurant.server.protocol.Response;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class ClientHandler implements Runnable {

    private static final String CMD_PLACE_ORDER          = "PLACE_ORDER";
    private static final String CMD_GET_MENU             = "GET_MENU";
    private static final String CMD_GET_ORDERS           = "GET_ORDERS";
    private static final String CMD_UPDATE_ORDER_STATUS  = "UPDATE_ORDER_STATUS";
    private static final String CMD_ADD_MENU_ITEM        = "ADD_MENU_ITEM";
    private static final String CMD_UPDATE_MENU_ITEM     = "UPDATE_MENU_ITEM";
    private static final String CMD_TOGGLE_ITEM          = "TOGGLE_ITEM";
    private static final String CMD_DELETE_MENU_ITEM     = "DELETE_MENU_ITEM";
    private static final String CMD_GET_ANALYTICS         = "GET_ANALYTICS";

    private final Socket       socket;
    private final OrderManager orderManager;
    private final Gson         gson;
    private final String       remoteAddr;

    public ClientHandler(Socket socket, OrderManager orderManager) {
        this.socket       = socket;
        this.orderManager = orderManager;
        this.gson         = new GsonBuilder().create();
        this.remoteAddr   = socket.getRemoteSocketAddress().toString();
    }

    private PrintWriter clientWriter;

    @Override
    public void run() {
        try (
            BufferedReader in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            PrintWriter    out = new PrintWriter(socket.getOutputStream(), true)
        ) {
            clientWriter = out;
            orderManager.subscribe(out);
            System.out.printf("[ClientHandler] Client connected: %s%n", remoteAddr);

            String line;
            while ((line = in.readLine()) != null) {
                if (line.isBlank()) continue;
                out.println(process(line.trim()));
            }
        } catch (IOException e) {
            if (!socket.isClosed()) {
                System.err.printf("[ClientHandler] I/O error for %s: %s%n", remoteAddr, e.getMessage());
            }
        } finally {
            if (clientWriter != null) orderManager.unsubscribe(clientWriter);
            closeQuietly();
            System.out.printf("[ClientHandler] Client disconnected: %s%n", remoteAddr);
        }
    }

    private String process(String rawJson) {
        Request req;
        try {
            req = gson.fromJson(rawJson, Request.class);
        } catch (JsonSyntaxException e) {
            return gson.toJson(Response.error("UNKNOWN", "Malformed JSON: " + e.getMessage()));
        }

        if (req == null || req.getType() == null) {
            return gson.toJson(Response.error("UNKNOWN", "Missing 'type' field"));
        }

        String reqId = req.getId();
        System.out.printf("[ClientHandler] %s ← %s%n", req.getType(), remoteAddr);

        Response resp = switch (req.getType().toUpperCase()) {
            case CMD_PLACE_ORDER          -> handlePlaceOrder(req, reqId);
            case CMD_GET_MENU             -> handleGetMenu(req, reqId);
            case CMD_GET_ORDERS           -> handleGetOrders(req, reqId);
            case CMD_UPDATE_ORDER_STATUS  -> handleUpdateOrderStatus(req, reqId);
            case CMD_ADD_MENU_ITEM        -> handleAddMenuItem(req, reqId);
            case CMD_UPDATE_MENU_ITEM    -> handleUpdateMenuItem(req, reqId);
            case CMD_TOGGLE_ITEM          -> handleToggleItem(req, reqId);
            case CMD_DELETE_MENU_ITEM     -> handleDeleteMenuItem(req, reqId);
            case CMD_GET_ANALYTICS        -> handleGetAnalytics(req, reqId);
            default -> Response.error(req.getType(),
                "Unknown command '" + req.getType() + "'. Supported: "
                + "PLACE_ORDER, GET_MENU, GET_ORDERS, UPDATE_ORDER_STATUS, ADD_MENU_ITEM, "
                + "UPDATE_MENU_ITEM, TOGGLE_ITEM, DELETE_MENU_ITEM, GET_ANALYTICS",
                reqId);
        };

        return gson.toJson(resp);
    }

    private Response handlePlaceOrder(Request req, String reqId) {
        if (req.getTableNumber() == null || req.getTableNumber() < 1)
            return Response.error(CMD_PLACE_ORDER, "Invalid or missing 'tableNumber' (must be ≥ 1)", reqId);
        if (req.getItems() == null || req.getItems().isEmpty())
            return Response.error(CMD_PLACE_ORDER, "'items' list is required and must not be empty", reqId);

        Order order = new Order(req.getTableNumber(),
                req.getCustomerName() != null ? req.getCustomerName() : "");
        if (req.getNotes() != null) order.setNotes(req.getNotes());

        for (Request.ItemRequest ir : req.getItems()) {
            if (ir.getMenuItemId() == null || ir.getMenuItemId().isBlank())
                return Response.error(CMD_PLACE_ORDER, "Each item must have a non-blank 'menuItemId'", reqId);
            Optional<MenuItem> found = orderManager.findMenuItemById(ir.getMenuItemId());
            if (found.isEmpty())
                return Response.error(CMD_PLACE_ORDER, "Menu item '" + ir.getMenuItemId() + "' not found", reqId);
            MenuItem item = found.get();
            if (!item.isAvailable())
                return Response.error(CMD_PLACE_ORDER, "'" + item.getName() + "' is currently unavailable", reqId);
            order.addItem(item, Math.max(1, ir.getQuantity()),
                    ir.getSpecialInstructions() != null ? ir.getSpecialInstructions() : "");
        }

        order.setStatus(OrderStatus.RECEIVED);
        try {
            orderManager.registerOrder(order);
        } catch (RuntimeException ex) {
            String detail = ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage();
            return Response.error(CMD_PLACE_ORDER, "Could not save order: " + detail, reqId);
        }

        JsonObject bc = broadcast("NEW_ORDER", OrderDto.from(order));
        orderManager.broadcast(gson.toJson(bc));

        return Response.ok(CMD_PLACE_ORDER, OrderDto.from(order), reqId);
    }

    private Response handleGetMenu(Request req, String reqId) {
        List<MenuItemDto> dtos = orderManager.getMenu().stream().map(MenuItemDto::from).toList();
        return Response.ok(CMD_GET_MENU, dtos, reqId);
    }

    private Response handleGetOrders(Request req, String reqId) {
        List<Order> orders;
        if (req.getStatus() != null && !req.getStatus().isBlank()) {
            OrderStatus filter;
            try {
                filter = OrderStatus.valueOf(req.getStatus().toUpperCase());
            } catch (IllegalArgumentException e) {
                return Response.error(CMD_GET_ORDERS,
                        "Unknown status filter: '" + req.getStatus() + "'", reqId);
            }
            orders = orderManager.getOrdersByStatus(filter);
        } else {
            orders = List.copyOf(orderManager.getAllOrders().values());
        }
        return Response.ok(CMD_GET_ORDERS, orders.stream().map(OrderDto::from).toList(), reqId);
    }

    private Response handleUpdateOrderStatus(Request req, String reqId) {
        if (req.getOrderId() == null || req.getOrderId().isBlank())
            return Response.error(CMD_UPDATE_ORDER_STATUS, "Missing 'orderId'", reqId);
        if (req.getStatus() == null || req.getStatus().isBlank())
            return Response.error(CMD_UPDATE_ORDER_STATUS, "Missing 'status'", reqId);

        OrderStatus newStatus;
        try {
            newStatus = OrderStatus.valueOf(req.getStatus().toUpperCase());
        } catch (IllegalArgumentException e) {
            return Response.error(CMD_UPDATE_ORDER_STATUS,
                    "Unknown status '" + req.getStatus() + "'", reqId);
        }

        if (!orderManager.updateStatus(req.getOrderId(), newStatus))
            return Response.error(CMD_UPDATE_ORDER_STATUS,
                    "Order '" + req.getOrderId() + "' not found", reqId);

        Order order = orderManager.getAllOrders().get(req.getOrderId());
        OrderDto dto = OrderDto.from(order);

        orderManager.broadcast(gson.toJson(broadcast("ORDER_UPDATE", dto)));

        return Response.ok(CMD_UPDATE_ORDER_STATUS, dto, reqId);
    }

    private Response handleAddMenuItem(Request req, String reqId) {
        if (req.getItemName() == null || req.getItemName().isBlank())
            return Response.error(CMD_ADD_MENU_ITEM, "Missing 'itemName'", reqId);
        if (req.getItemCategory() == null || req.getItemCategory().isBlank())
            return Response.error(CMD_ADD_MENU_ITEM, "Missing 'itemCategory'", reqId);
        if (req.getItemPrice() == null || req.getItemPrice() < 0)
            return Response.error(CMD_ADD_MENU_ITEM, "Missing or negative 'itemPrice'", reqId);

        String id = req.getItemId() != null && !req.getItemId().isBlank()
                ? req.getItemId()
                : UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        MenuItem item = new MenuItem(id,
                req.getItemName(),
                req.getItemDescription() != null ? req.getItemDescription() : "",
                req.getItemPrice(),
                req.getItemCategory());
        if (req.getItemImagePath() != null) item.setImagePath(req.getItemImagePath());

        orderManager.addMenuItem(item);

        orderManager.broadcast(gson.toJson(broadcast("MENU_UPDATED", MenuItemDto.from(item))));

        return Response.ok(CMD_ADD_MENU_ITEM, MenuItemDto.from(item), reqId);
    }

    private Response handleUpdateMenuItem(Request req, String reqId) {
        if (req.getItemId() == null || req.getItemId().isBlank())
            return Response.error(CMD_UPDATE_MENU_ITEM, "Missing 'itemId'", reqId);

        boolean updated = orderManager.replaceMenuItem(
                req.getItemId(),
                req.getItemName(),
                req.getItemPrice(),
                req.getItemDescription(),
                req.getItemCategory());

        if (!updated)
            return Response.error(CMD_UPDATE_MENU_ITEM,
                    "Item '" + req.getItemId() + "' not found", reqId);

        Optional<MenuItem> item = orderManager.findMenuItemById(req.getItemId());
        MenuItemDto dto = item.map(MenuItemDto::from).orElse(null);

        orderManager.broadcast(gson.toJson(broadcast("MENU_UPDATED", dto)));
        return Response.ok(CMD_UPDATE_MENU_ITEM, dto, reqId);
    }

    private Response handleToggleItem(Request req, String reqId) {
        if (req.getItemId() == null || req.getItemId().isBlank())
            return Response.error(CMD_TOGGLE_ITEM, "Missing 'itemId'", reqId);
        if (req.getAvailable() == null)
            return Response.error(CMD_TOGGLE_ITEM, "Missing 'available' (true/false)", reqId);

        boolean updated = orderManager.setItemAvailability(req.getItemId(), req.getAvailable());
        if (!updated)
            return Response.error(CMD_TOGGLE_ITEM, "Item '" + req.getItemId() + "' not found", reqId);

        Optional<MenuItem> item = orderManager.findMenuItemById(req.getItemId());
        MenuItemDto dto = item.map(MenuItemDto::from).orElse(null);
        orderManager.broadcast(gson.toJson(broadcast("MENU_UPDATED", dto)));
        return Response.ok(CMD_TOGGLE_ITEM, dto, reqId);
    }

    private Response handleDeleteMenuItem(Request req, String reqId) {
        if (req.getItemId() == null || req.getItemId().isBlank())
            return Response.error(CMD_DELETE_MENU_ITEM, "Missing 'itemId'", reqId);
        String err = orderManager.removeMenuItem(req.getItemId());
        if (err != null)
            return Response.error(CMD_DELETE_MENU_ITEM, err, reqId);
        JsonObject payload = new JsonObject();
        payload.addProperty("id", req.getItemId());
        orderManager.broadcast(gson.toJson(broadcast("MENU_DELETED", payload)));
        return Response.ok(CMD_DELETE_MENU_ITEM, payload, reqId);
    }

    private Response handleGetAnalytics(Request req, String reqId) {
        var snap = orderManager.getAnalyticsToday();
        JsonObject data = new JsonObject();
        data.addProperty("totalOrdersToday", snap.totalOrdersToday());
        data.addProperty("revenueToday", snap.revenueToday());
        data.add("popularItems", gson.toJsonTree(snap.popularItems()));
        data.add("revenueByDay", gson.toJsonTree(orderManager.getRevenueByDay(14)));
        return Response.ok(CMD_GET_ANALYTICS, data, reqId);
    }

    private JsonObject broadcast(String broadcastType, Object data) {
        JsonObject bc = new JsonObject();
        bc.addProperty("broadcastType", broadcastType);
        bc.add("data", gson.toJsonTree(data));
        return bc;
    }

    private void closeQuietly() {
        try { socket.close(); } catch (IOException ignored) {}
    }
}
