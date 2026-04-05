package com.restaurant.kitchen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.restaurant.model.MenuItem;
import com.restaurant.model.Order;
import com.restaurant.model.OrderItem;
import com.restaurant.model.OrderStatus;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.ConcurrentHashMap;

public class KitchenController {

    private final ObservableList<Order> newOrders       = FXCollections.observableArrayList();
    private final ObservableList<Order> preparingOrders = FXCollections.observableArrayList();
    private final ObservableList<Order> readyOrders     = FXCollections.observableArrayList();

    private VBox newCards, preparingCards, readyCards;
    private Label newBadge, preparingBadge, readyBadge;
    private Label totalActiveLabel;

    private final KitchenServerConnection server = new KitchenServerConnection();
    private int orderCounter = 0;

    
    private final Set<String> priorityOrderIds = ConcurrentHashMap.newKeySet();

    private static final Object[][] SAMPLE_ITEMS = {
        {"B1", "Classic Burger",     9.99,  "Mains"},
        {"P1", "Margherita Pizza",  12.99,  "Mains"},
        {"S1", "Caesar Salad",       7.49,  "Starters"},
        {"DR1","Cola",               2.49,  "Drinks"},
        {"P2", "Pepperoni Pizza",   14.99,  "Mains"},
        {"D1", "Choc Lava Cake",     5.49,  "Desserts"},
        {"B2", "Cheeseburger",      11.49,  "Mains"},
        {"D2", "Ice Cream",          3.99,  "Desserts"},
    };

    public void start(Stage stage) {
        newCards       = makeLaneCards();
        preparingCards = makeLaneCards();
        readyCards     = makeLaneCards();
        newBadge       = makeBadge("lane-count-new");
        preparingBadge = makeBadge("lane-count-preparing");
        readyBadge     = makeBadge("lane-count-ready");

        showEmpty(newCards,       "No new orders");
        showEmpty(preparingCards, "Nothing being prepared");
        showEmpty(readyCards,     "No orders ready");

        newOrders.addListener((ListChangeListener<Order>) c ->
            refresh(newCards,       newOrders,       OrderStatus.PREPARING, "card-new",       newBadge));
        preparingOrders.addListener((ListChangeListener<Order>) c ->
            refresh(preparingCards, preparingOrders, OrderStatus.READY,     "card-preparing", preparingBadge));
        readyOrders.addListener((ListChangeListener<Order>) c ->
            refresh(readyCards,     readyOrders,     OrderStatus.COMPLETED, "card-ready",     readyBadge));

        BorderPane root = new BorderPane();
        root.getStyleClass().add("dashboard-root");
        root.setTop(buildHeader());
        root.setCenter(buildDashboard());

        Scene scene = new Scene(root);
        scene.getStylesheets().add(getClass().getResource("/kitchen-theme.css").toExternalForm());

        stage.setTitle("Kitchen Display System");
        stage.setMaximized(true);
        stage.setScene(scene);
        stage.show();

        server.setBroadcastListener(this::onBroadcast);
        server.connect();

        startTimers();
    }

    private void syncOrdersFromServer() {
        server.requestOrders(resp -> Platform.runLater(() -> {
            if (!resp.has("success") || !resp.get("success").getAsBoolean()) return;
            if (!resp.has("data") || !resp.get("data").isJsonArray()) return;
            JsonArray arr = resp.getAsJsonArray("data");
            newOrders.clear();
            preparingOrders.clear();
            readyOrders.clear();
            priorityOrderIds.clear();
            for (JsonElement el : arr) {
                try {
                    placeOrderInLane(orderFromServerDto(el.getAsJsonObject()));
                } catch (Exception ex) {
                    System.err.println("[Kitchen] sync order: " + ex.getMessage());
                }
            }
        }));
    }

    private void placeOrderInLane(Order order) {
        switch (order.getStatus()) {
            case RECEIVED -> newOrders.add(order);
            case PREPARING -> preparingOrders.add(order);
            case READY -> readyOrders.add(order);
            default -> { }
        }
    }

    private void removeOrderEverywhere(String orderId) {
        newOrders.removeIf(o -> o.getOrderId().equals(orderId));
        preparingOrders.removeIf(o -> o.getOrderId().equals(orderId));
        readyOrders.removeIf(o -> o.getOrderId().equals(orderId));
    }

    private Order orderFromServerDto(JsonObject data) throws DateTimeParseException {
        String orderId = data.get("orderId").getAsString();
        int tableNum = data.get("tableNumber").getAsInt();
        String customer = data.has("customerName") ? data.get("customerName").getAsString() : "";
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        LocalDateTime created = LocalDateTime.parse(data.get("createdAt").getAsString(), fmt);
        LocalDateTime updated = LocalDateTime.parse(data.get("updatedAt").getAsString(), fmt);
        OrderStatus st = OrderStatus.valueOf(data.get("status").getAsString());
        String notes = data.has("notes") && !data.get("notes").isJsonNull()
                ? data.get("notes").getAsString() : "";
        Order order = new Order(orderId, tableNum, customer, created, updated, st, notes);
        JsonArray items = data.getAsJsonArray("items");
        if (items != null) {
            for (int i = 0; i < items.size(); i++) {
                JsonObject item = items.get(i).getAsJsonObject();
                String id = item.get("menuItemId").getAsString();
                String name = item.has("menuItemName") ? item.get("menuItemName").getAsString() : id;
                double price = item.has("unitPrice") ? item.get("unitPrice").getAsDouble() : 0;
                String cat = item.has("category") ? item.get("category").getAsString() : "Mains";
                int qty = item.has("quantity") ? item.get("quantity").getAsInt() : 1;
                String spec = item.has("specialInstructions") && !item.get("specialInstructions").isJsonNull()
                        ? item.get("specialInstructions").getAsString() : "";
                order.addItem(new MenuItem(id, name, price, cat), qty, spec);
            }
        }
        return order;
    }

    private VBox buildHeader() {
        Label titleLbl = new Label("\uD83C\uDF73  Kitchen Dashboard");
        titleLbl.getStyleClass().add("header-title");

        totalActiveLabel = new Label("Active: 0 orders");
        totalActiveLabel.getStyleClass().add("header-stat");

        Label statusLbl = new Label("\u25CF Connecting\u2026");
        statusLbl.getStyleClass().addAll("server-status", "status-connecting");
        server.setStateListener(s -> Platform.runLater(() -> {
            switch (s) {
                case CONNECTED -> {
                    statusLbl.setText("\u25CF Online");
                    statusLbl.getStyleClass().setAll("server-status", "status-connected");
                    syncOrdersFromServer();
                }
                case CONNECTING -> { statusLbl.setText("\u25CF Connecting\u2026"); statusLbl.getStyleClass().setAll("server-status", "status-connecting"); }
                case ERROR, DISCONNECTED -> { statusLbl.setText("\u25CF Offline"); statusLbl.getStyleClass().setAll("server-status", "status-error"); }
            }
        }));

        Label clockLbl = new Label();
        clockLbl.getStyleClass().add("header-clock");
        startClock(clockLbl);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox topBar = new HBox(16, titleLbl, spacer, totalActiveLabel, statusLbl, clockLbl);
        topBar.getStyleClass().add("header-bar");
        topBar.setAlignment(Pos.CENTER_LEFT);

        Button simBtn   = new Button("+ Simulate New Order");
        simBtn.getStyleClass().add("simulate-btn");
        simBtn.setOnAction(e -> simulateNewOrder());

        Button clearBtn = new Button("Clear Completed");
        clearBtn.getStyleClass().add("clear-btn");
        clearBtn.setOnAction(e -> readyOrders.clear());

        HBox toolbar = new HBox(10, simBtn, clearBtn);
        toolbar.getStyleClass().add("toolbar");
        toolbar.setAlignment(Pos.CENTER_LEFT);

        return new VBox(topBar, toolbar);
    }

    private HBox buildDashboard() {
        VBox newLane  = buildLane("\uD83C\uDD95  New Orders", newBadge,
                "lane-header-new", "lane-title-new", newCards);
        VBox prepLane = buildLane("\uD83D\uDD25  Preparing",  preparingBadge,
                "lane-header-preparing", "lane-title-preparing", preparingCards);
        VBox rLane    = buildLane("\u2705  Ready",            readyBadge,
                "lane-header-ready", "lane-title-ready", readyCards);

        HBox.setHgrow(newLane,  Priority.ALWAYS);
        HBox.setHgrow(prepLane, Priority.ALWAYS);
        HBox.setHgrow(rLane,    Priority.ALWAYS);

        HBox dash = new HBox(12, newLane, prepLane, rLane);
        dash.getStyleClass().add("dashboard-content");
        VBox.setVgrow(dash, Priority.ALWAYS);
        return dash;
    }

    private VBox buildLane(String title, Label badge, String hdrClass, String titleClass, VBox cards) {
        Label titleLbl = new Label(title);
        titleLbl.getStyleClass().add(titleClass);

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        HBox hdr = new HBox(10, titleLbl, sp, badge);
        hdr.getStyleClass().addAll("lane-header", hdrClass);
        hdr.setAlignment(Pos.CENTER_LEFT);

        ScrollPane scroll = new ScrollPane(cards);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("lane-scroll");
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox lane = new VBox(hdr, scroll);
        lane.getStyleClass().add("lane-column");
        VBox.setVgrow(lane, Priority.ALWAYS);
        return lane;
    }

    private VBox buildCard(Order order, ObservableList<Order> from,
                           OrderStatus next, String cardClass, Runnable refreshCb) {
        boolean isPriority = priorityOrderIds.contains(order.getOrderId());

        VBox tableBox = new VBox(-2);
        Label tw = new Label("TABLE"); tw.getStyleClass().add("card-table-word");
        Label tn = new Label(String.valueOf(order.getTableNumber())); tn.getStyleClass().add("card-table-number");
        tableBox.getChildren().addAll(tw, tn);

        Label idLbl = new Label("#" + order.getOrderId()); idLbl.getStyleClass().add("card-order-id");

        long minutes = java.time.Duration.between(order.getCreatedAt(), LocalDateTime.now()).toMinutes();
        Label elapsedLbl = new Label("\u23F1 " + (minutes < 1 ? "just now" : minutes + "m"));
        elapsedLbl.getStyleClass().add(minutes >= 10 ? "card-elapsed-urgent" : "card-elapsed");

        Button priBtn = new Button(isPriority ? "\uD83D\uDEA8  Urgent" : "\u2191  Priority");
        priBtn.getStyleClass().add(isPriority ? "priority-btn-active" : "priority-btn");
        priBtn.setOnAction(e -> {
            String id = order.getOrderId();
            if (!priorityOrderIds.remove(id)) priorityOrderIds.add(id);
            refreshCb.run();
        });

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        HBox cardTop = new HBox(8, tableBox, idLbl, sp, elapsedLbl, priBtn);
        cardTop.getStyleClass().add("card-header");
        cardTop.setAlignment(Pos.CENTER_LEFT);

        Region div1 = makeDivider();

        Label priorityBanner = null;
        if (isPriority) {
            priorityBanner = new Label("\uD83D\uDEA8  PRIORITY ORDER  —  Rush this to the pass");
            priorityBanner.getStyleClass().add("priority-banner");
            priorityBanner.setMaxWidth(Double.MAX_VALUE);
        }

        VBox itemsBox = new VBox(5);
        itemsBox.getStyleClass().add("card-items-box");
        order.getItems().forEach(oi -> itemsBox.getChildren().add(buildItemRow(oi)));
        if (!order.getNotes().isEmpty()) {
            Label n = new Label("\uD83D\uDCDD " + order.getNotes());
            n.getStyleClass().add("card-notes"); n.setWrapText(true);
            itemsBox.getChildren().add(n);
        }

        Region div2 = makeDivider();

        int units = order.getTotalItemCount();
        Label sumLbl = new Label(units + (units == 1 ? " item" : " items") +
                "  \u00B7  $" + String.format("%.2f", order.getTotal()));
        sumLbl.getStyleClass().add("card-summary");

        String btnText = switch (next) {
            case PREPARING -> "\u25B6  Start Preparing";
            case READY     -> "\u2713  Mark Ready";
            case COMPLETED -> "\u2714  Complete Order";
            default        -> "Advance";
        };
        String btnClass = switch (next) {
            case PREPARING -> "action-btn-amber";
            case READY     -> "action-btn-blue";
            case COMPLETED -> "action-btn-green";
            default        -> "action-btn-blue";
        };

        Button btn = new Button(btnText);
        btn.getStyleClass().addAll("action-btn", btnClass);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setOnAction(e -> advanceOrder(order, from, next));

        VBox card = new VBox();
        card.getStyleClass().addAll("order-card", cardClass);
        if (isPriority) card.getStyleClass().add("card-priority");

        card.getChildren().add(cardTop);
        if (priorityBanner != null) card.getChildren().add(priorityBanner);
        card.getChildren().addAll(div1, itemsBox, div2, sumLbl, btn);
        return card;
    }

    private HBox buildItemRow(OrderItem item) {
        Label qty  = new Label(item.getQuantity() > 1 ? item.getQuantity() + "\u00D7" : "   ");
        qty.getStyleClass().add("item-qty");
        Label name = new Label(item.getMenuItem().getName());
        name.getStyleClass().add("item-name"); name.setWrapText(true);
        HBox.setHgrow(name, Priority.ALWAYS);
        HBox row = new HBox(8, qty, name);
        row.getStyleClass().add("item-row"); row.setAlignment(Pos.CENTER_LEFT);
        if (!item.getSpecialInstructions().isEmpty()) {
            Label note = new Label("(" + item.getSpecialInstructions() + ")");
            note.getStyleClass().add("item-note");
            row.getChildren().add(note);
        }
        return row;
    }

    private Region makeDivider() {
        Region r = new Region(); r.getStyleClass().add("card-divider"); r.setMaxWidth(Double.MAX_VALUE);
        return r;
    }

    private VBox makeLaneCards() {
        VBox b = new VBox(10); b.getStyleClass().add("lane-cards"); return b;
    }

    private Label makeBadge(String cls) {
        Label l = new Label("0"); l.getStyleClass().addAll("lane-count", cls); l.setVisible(false); return l;
    }

    private void showEmpty(VBox c, String msg) {
        Label l = new Label(msg); l.getStyleClass().add("empty-lane-msg");
        l.setMaxWidth(Double.MAX_VALUE); l.setAlignment(Pos.CENTER);
        c.getChildren().add(l);
    }

    private void refresh(VBox container, ObservableList<Order> orders,
                         OrderStatus next, String cardClass, Label badge) {
        container.getChildren().clear();
        if (orders.isEmpty()) {
            badge.setVisible(false);
            showEmpty(container, switch (next) {
                case PREPARING -> "No new orders";
                case READY     -> "Nothing being prepared";
                case COMPLETED -> "No orders ready";
                default        -> "Empty";
            });
        } else {
            badge.setText(String.valueOf(orders.size())); badge.setVisible(true);
            Runnable refreshCb = () -> refresh(container, orders, next, cardClass, badge);
            orders.stream()
                .sorted((a, b) -> {
                    boolean pa = priorityOrderIds.contains(a.getOrderId());
                    boolean pb = priorityOrderIds.contains(b.getOrderId());
                    if (pa != pb) return pa ? -1 : 1;
                    return a.getCreatedAt().compareTo(b.getCreatedAt());
                })
                .forEach(o -> container.getChildren().add(buildCard(o, orders, next, cardClass, refreshCb)));
        }
        int total = newOrders.size() + preparingOrders.size() + readyOrders.size();
        totalActiveLabel.setText("Active: " + total + (total == 1 ? " order" : " orders"));
    }

    private void advanceOrder(Order order, ObservableList<Order> from, OrderStatus next) {
        from.remove(order);
        priorityOrderIds.remove(order.getOrderId());
        order.setStatus(next);
        switch (next) {
            case PREPARING -> preparingOrders.add(order);
            case READY     -> readyOrders.add(order);
            case COMPLETED -> {}
            default -> {}
        }
        server.updateOrderStatus(order.getOrderId(), next.name());
    }

    private void onBroadcast(JsonObject msg) {
        String type = msg.has("broadcastType") ? msg.get("broadcastType").getAsString() : "";
        if (!"NEW_ORDER".equals(type) && !"ORDER_UPDATE".equals(type)) return;

        JsonObject data = msg.getAsJsonObject("data");
        if (data == null) return;

        try {
            Order order = orderFromServerDto(data);
            Platform.runLater(() -> {
                removeOrderEverywhere(order.getOrderId());
                placeOrderInLane(order);
            });
        } catch (Exception e) {
            System.err.println("[KitchenApp] Failed to parse broadcast: " + e.getMessage());
        }
    }

    private void simulateNewOrder() {
        orderCounter++;
        int tableNum  = (orderCounter % 10) + 1;
        int itemCount = (orderCounter % 3) + 1;
        Order order   = new Order(tableNum);
        for (int i = 0; i < itemCount; i++) {
            Object[] row = SAMPLE_ITEMS[(orderCounter + i) % SAMPLE_ITEMS.length];
            MenuItem item = new MenuItem((String) row[0], (String) row[1], (double) row[2], (String) row[3]);
            order.addItem(item, (i == 0 && orderCounter % 4 == 0) ? 2 : 1);
        }
        order.setStatus(OrderStatus.RECEIVED);
        newOrders.add(order);
    }

    private void startClock(Label lbl) {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("HH:mm:ss");
        lbl.setText(LocalTime.now().format(fmt));
        Timer t = new Timer(true);
        t.scheduleAtFixedRate(new TimerTask() {
            @Override public void run() {
                Platform.runLater(() -> lbl.setText(LocalTime.now().format(fmt)));
            }
        }, 1000, 1000);
    }

    private void startTimers() {
        Timeline elapsed = new Timeline(new KeyFrame(Duration.minutes(1), e -> {
            refresh(newCards,       newOrders,       OrderStatus.PREPARING, "card-new",       newBadge);
            refresh(preparingCards, preparingOrders, OrderStatus.READY,     "card-preparing", preparingBadge);
            refresh(readyCards,     readyOrders,     OrderStatus.COMPLETED, "card-ready",     readyBadge);
        }));
        elapsed.setCycleCount(Timeline.INDEFINITE);
        elapsed.play();
    }

}
