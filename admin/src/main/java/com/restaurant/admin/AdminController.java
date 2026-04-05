package com.restaurant.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class AdminController {

    private final AdminServerConnection server = new AdminServerConnection();

    private final List<JsonObject> menuItems = new ArrayList<>();

    private final List<JsonObject> orders = new ArrayList<>();
    private String orderFilter = "ALL";

    private Label serverStatusLbl;

    private VBox menuListBox;
    private Label formTitleLbl;
    private TextField nameField;
    private ComboBox<String> categoryBox;
    private TextField priceField;
    private TextArea descField;
    private ImageView imgPreview;
    private Label imgPathLbl;
    private String selectedImagePath = null;

    private VBox ordersBox;
    private Label orderCountLbl;

    private Label analyticsOrdersLbl;
    private Label analyticsRevenueLbl;
    private VBox popularBarsBox;

    private static final List<String> CATEGORIES =
            List.of("Mains", "Starters", "Desserts", "Drinks");

    public void start(Stage stage) {
        SplitPane menuSplit = buildMenuSplit();
        VBox ordersPanel = buildOrdersPanel();
        VBox analyticsPanel = buildAnalyticsPanel();

        BorderPane mainArea = new BorderPane();
        mainArea.setCenter(menuSplit);

        ToggleGroup navGroup = new ToggleGroup();
        ToggleButton navOrders = navToggle("Orders", navGroup);
        ToggleButton navMenu = navToggle("Menu", navGroup);
        ToggleButton navAnalytics = navToggle("Analytics", navGroup);
        navMenu.setSelected(true);

        navOrders.setOnAction(e -> mainArea.setCenter(ordersPanel));
        navMenu.setOnAction(e -> mainArea.setCenter(menuSplit));
        navAnalytics.setOnAction(e -> {
            mainArea.setCenter(analyticsPanel);
            loadAnalyticsFromServer();
        });

        Region navSpacer = new Region();
        VBox.setVgrow(navSpacer, Priority.ALWAYS);
        VBox sidebar = new VBox(10, navOrders, navMenu, navAnalytics, navSpacer);
        sidebar.getStyleClass().add("admin-sidebar");
        sidebar.setPadding(new Insets(24, 16, 24, 16));
        sidebar.setPrefWidth(196);
        sidebar.setMinWidth(196);

        BorderPane root = new BorderPane();
        root.getStyleClass().add("admin-root");
        root.setTop(buildHeader());
        root.setLeft(sidebar);
        root.setCenter(mainArea);

        Scene scene = new Scene(root, 1100, 720);
        scene.getStylesheets().add(getClass().getResource("/admin-theme.css").toExternalForm());

        stage.setTitle("Restaurant Admin");
        stage.setScene(scene);
        stage.setMinWidth(950);
        stage.setMinHeight(620);
        stage.show();

        server.setStateListener(this::onConnectionState);
        server.setBroadcastListener(this::onBroadcast);
        server.connect();
        stage.setOnCloseRequest(e -> server.disconnect());
    }

    private ToggleButton navToggle(String label, ToggleGroup group) {
        ToggleButton b = new ToggleButton(label);
        b.setToggleGroup(group);
        b.setMaxWidth(Double.MAX_VALUE);
        b.getStyleClass().add("admin-nav-btn");
        return b;
    }

    private VBox buildAnalyticsPanel() {
        Label heading = new Label("Analytics");
        heading.getStyleClass().add("panel-title");

        analyticsOrdersLbl = new Label("Total orders today: —");
        analyticsOrdersLbl.getStyleClass().add("analytics-stat");
        analyticsRevenueLbl = new Label("Revenue today: —");
        analyticsRevenueLbl.getStyleClass().add("analytics-stat");

        Label popularHeading = new Label("Popular items (today)");
        popularHeading.getStyleClass().add("analytics-subhead");
        popularBarsBox = new VBox(10);
        popularBarsBox.getStyleClass().add("popular-bars");
        ScrollPane popularScroll = new ScrollPane(popularBarsBox);
        popularScroll.setFitToWidth(true);
        popularScroll.setPrefHeight(380);
        popularScroll.getStyleClass().add("admin-scroll");

        Button refreshBtn = new Button("Refresh data");
        refreshBtn.getStyleClass().add("secondary-btn");
        refreshBtn.setOnAction(e -> loadAnalyticsFromServer());

        VBox panel = new VBox(14, heading, analyticsOrdersLbl, analyticsRevenueLbl,
                popularHeading, popularScroll, refreshBtn);
        panel.setPadding(new Insets(16));
        VBox.setVgrow(popularScroll, Priority.ALWAYS);
        panel.getStyleClass().add("analytics-panel");
        return panel;
    }

    private void loadAnalyticsFromServer() {
        JsonObject req = new JsonObject();
        req.addProperty("type", "GET_ANALYTICS");
        server.send(req, resp -> Platform.runLater(() -> {
            if (!resp.has("success") || !resp.get("success").getAsBoolean()) {
                showToast("Analytics request failed");
                return;
            }
            JsonObject d = resp.getAsJsonObject("data");
            if (d == null) return;
            int orders = d.get("totalOrdersToday").getAsInt();
            double rev = d.get("revenueToday").getAsDouble();
            analyticsOrdersLbl.setText("Total orders today: " + orders);
            analyticsRevenueLbl.setText(String.format("Revenue today: $%.2f", rev));
            popularBarsBox.getChildren().clear();
            if (d.has("popularItems") && d.get("popularItems").isJsonArray()) {
                JsonArray arr = d.getAsJsonArray("popularItems");
                int max = 1;
                for (JsonElement el : arr) {
                    int q = el.getAsJsonObject().get("quantitySold").getAsInt();
                    if (q > max) max = q;
                }
                for (JsonElement el : arr) {
                    JsonObject o = el.getAsJsonObject();
                    String n = o.get("name").getAsString();
                    int q = o.get("quantitySold").getAsInt();
                    Label nameLbl = new Label(n);
                    nameLbl.setMinWidth(160);
                    nameLbl.getStyleClass().add("popular-item-name");
                    ProgressBar bar = new ProgressBar(Math.min(1.0, (double) q / max));
                    bar.setPrefWidth(220);
                    bar.getStyleClass().add("popular-bar");
                    Label qtyLbl = new Label("×" + q);
                    qtyLbl.getStyleClass().add("popular-item-qty");
                    HBox row = new HBox(12, nameLbl, bar, qtyLbl);
                    row.setAlignment(Pos.CENTER_LEFT);
                    popularBarsBox.getChildren().add(row);
                }
            }
        }));
    }

    private void deleteMenuItem(String id) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Remove this item from the menu?", ButtonType.OK, ButtonType.CANCEL);
        confirm.setHeaderText(null);
        confirm.setTitle("Delete item");
        confirm.showAndWait().ifPresent(bt -> {
            if (bt != ButtonType.OK) return;
            JsonObject req = new JsonObject();
            req.addProperty("type", "DELETE_MENU_ITEM");
            req.addProperty("itemId", id);
            server.send(req, resp -> Platform.runLater(() -> {
                if (resp.has("success") && resp.get("success").getAsBoolean()) {
                    menuItems.removeIf(m -> m.get("id").getAsString().equals(id));
                    populateMenuList();
                    showToast("Item removed");
                } else {
                    String err = resp.has("error") ? resp.get("error").getAsString() : "Delete failed";
                    showAlert(err);
                }
            }));
        });
    }

    private HBox buildHeader() {
        Label titleLbl = new Label("\uD83D\uDEE0\uFE0F  Restaurant Admin");
        titleLbl.getStyleClass().add("admin-header-title");

        serverStatusLbl = new Label("\u25CF Connecting\u2026");
        serverStatusLbl.getStyleClass().addAll("server-status", "status-connecting");

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        HBox bar = new HBox(16, titleLbl, sp, serverStatusLbl);
        bar.getStyleClass().add("admin-header");
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    private SplitPane buildMenuSplit() {
        SplitPane split = new SplitPane(buildListPanel(), buildFormPanel());
        split.setDividerPositions(0.44);
        return split;
    }

    private VBox buildListPanel() {
        Label title = new Label("Menu Items");
        title.getStyleClass().add("panel-title");

        menuListBox = new VBox(0);
        menuListBox.getStyleClass().add("menu-list");

        ScrollPane scroll = new ScrollPane(menuListBox);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("admin-scroll");
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        Button reloadBtn = new Button("\u21BB  Reload from Server");
        reloadBtn.getStyleClass().add("secondary-btn");
        reloadBtn.setMaxWidth(Double.MAX_VALUE);
        reloadBtn.setOnAction(e -> loadMenuFromServer());

        VBox panel = new VBox(10, title, scroll, reloadBtn);
        panel.getStyleClass().add("list-panel");
        panel.setPadding(new Insets(16));
        return panel;
    }

    private void populateMenuList() {
        menuListBox.getChildren().clear();
        if (menuItems.isEmpty()) {
            Label empty = new Label("No items yet — add one on the right\nor connect to the server.");
            empty.getStyleClass().add("empty-list-msg");
            empty.setWrapText(true);
            menuListBox.getChildren().add(empty);
            return;
        }
        for (JsonObject item : menuItems) {
            menuListBox.getChildren().add(buildMenuRow(item));
        }
    }

    private HBox buildMenuRow(JsonObject item) {
        String  id       = item.get("id").getAsString();
        String  name     = item.get("name").getAsString();
        String  category = item.get("category").getAsString();
        double  price    = item.get("price").getAsDouble();
        boolean avail    = !item.has("available") || item.get("available").getAsBoolean();

        Label emojiLbl = new Label(emojiFor(category));
        emojiLbl.getStyleClass().add("row-emoji");

        Label nameLbl = new Label(name);
        nameLbl.getStyleClass().add("row-name");

        ComboBox<String> catEdit = new ComboBox<>();
        catEdit.getItems().addAll(CATEGORIES);
        catEdit.setValue(category);
        catEdit.getStyleClass().add("admin-combo");
        catEdit.setPrefWidth(150);

        TextField priceEdit = new TextField(String.format("%.2f", price));
        priceEdit.getStyleClass().add("price-edit-field");
        priceEdit.setPrefWidth(72);
        priceEdit.setPromptText("0.00");
        priceEdit.setOnAction(e -> savePriceUpdate(id, priceEdit, catEdit, item));
        priceEdit.focusedProperty().addListener((obs, wasF, isF) -> {
            if (!isF) savePriceUpdate(id, priceEdit, catEdit, item);
        });

        Label dollarLbl = new Label("$");
        dollarLbl.getStyleClass().add("row-price-symbol");

        HBox priceRow = new HBox(2, dollarLbl, priceEdit);
        priceRow.setAlignment(Pos.CENTER_LEFT);

        VBox meta = new VBox(3, nameLbl, new HBox(8, catEdit, priceRow));
        HBox.setHgrow(meta, Priority.ALWAYS);

        ToggleButton toggleBtn = new ToggleButton(avail ? "Available" : "Unavailable");
        toggleBtn.setSelected(avail);
        toggleBtn.getStyleClass().add(avail ? "toggle-available" : "toggle-unavailable");
        toggleBtn.setOnAction(e -> {
            boolean nowAvail = toggleBtn.isSelected();
            toggleBtn.setText(nowAvail ? "Available" : "Unavailable");
            toggleBtn.getStyleClass().setAll(nowAvail ? "toggle-available" : "toggle-unavailable");
            sendToggle(id, nowAvail);
            item.addProperty("available", nowAvail);
        });

        Button delBtn = new Button("Delete");
        delBtn.getStyleClass().add("danger-btn");
        delBtn.setOnAction(e -> deleteMenuItem(id));

        HBox row = new HBox(10, emojiLbl, meta, toggleBtn, delBtn);
        row.getStyleClass().add("menu-row");
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(10, 12, 10, 12));
        return row;
    }

    private void savePriceUpdate(String itemId, TextField priceEdit, ComboBox<String> catEdit, JsonObject item) {
        String raw = priceEdit.getText().trim();
        double newPrice;
        try {
            newPrice = Double.parseDouble(raw);
            if (newPrice < 0) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            priceEdit.setText(String.format("%.2f", item.get("price").getAsDouble()));
            return;
        }
        double oldPrice = item.get("price").getAsDouble();
        String oldCat = item.has("category") ? item.get("category").getAsString() : "";
        String newCat = catEdit.getValue();
        if (Math.abs(newPrice - oldPrice) < 0.001 && (newCat == null || newCat.equalsIgnoreCase(oldCat)))
            return;

        JsonObject req = new JsonObject();
        req.addProperty("type", "UPDATE_MENU_ITEM");
        req.addProperty("itemId", itemId);
        req.addProperty("itemPrice", newPrice);
        if (newCat != null && !newCat.isBlank()) req.addProperty("itemCategory", newCat);

        server.send(req, resp -> Platform.runLater(() -> {
            if (resp.has("success") && resp.get("success").getAsBoolean()) {
                item.addProperty("price", newPrice);
                if (newCat != null && !newCat.isBlank()) item.addProperty("category", newCat);
                priceEdit.setText(String.format("%.2f", newPrice));
                catEdit.setValue(newCat);
                showToast("Price updated to $" + String.format("%.2f", newPrice));
            } else {
                priceEdit.setText(String.format("%.2f", oldPrice));
                showToast("Update failed");
            }
        }));
    }

    private VBox buildFormPanel() {
        formTitleLbl = new Label("Add New Item");
        formTitleLbl.getStyleClass().add("panel-title");

        Label nameLbl = new Label("Name *");
        nameLbl.getStyleClass().add("field-label");
        nameField = new TextField();
        nameField.setPromptText("e.g. Veggie Burger");
        nameField.getStyleClass().add("admin-field");

        Label catLbl = new Label("Category *");
        catLbl.getStyleClass().add("field-label");
        categoryBox = new ComboBox<>();
        categoryBox.getItems().addAll(CATEGORIES);
        categoryBox.setValue("Mains");
        categoryBox.getStyleClass().add("admin-combo");
        categoryBox.setMaxWidth(Double.MAX_VALUE);

        Label priceLbl = new Label("Price ($) *");
        priceLbl.getStyleClass().add("field-label");
        priceField = new TextField();
        priceField.setPromptText("e.g. 9.99");
        priceField.getStyleClass().add("admin-field");
        priceField.setMaxWidth(120);

        Label descLbl = new Label("Description");
        descLbl.getStyleClass().add("field-label");
        descField = new TextArea();
        descField.setPromptText("Short description shown to customers\u2026");
        descField.getStyleClass().add("admin-textarea");
        descField.setPrefRowCount(3);
        descField.setWrapText(true);

        Label imgLbl = new Label("Image (optional)");
        imgLbl.getStyleClass().add("field-label");

        imgPreview = new ImageView();
        imgPreview.setFitWidth(180);
        imgPreview.setFitHeight(120);
        imgPreview.setPreserveRatio(false);

        StackPane imgBox = new StackPane(imgPreview);
        imgBox.getStyleClass().add("img-preview-box");
        imgBox.setPrefSize(180, 120);
        imgBox.setMinSize(180, 120);
        imgBox.setMaxSize(180, 120);

        imgPathLbl = new Label("No image selected");
        imgPathLbl.getStyleClass().add("img-path-label");
        imgPathLbl.setWrapText(true);
        imgPathLbl.setMaxWidth(220);

        Button uploadBtn = new Button("\uD83D\uDCC2  Upload Image");
        uploadBtn.getStyleClass().add("upload-btn");
        uploadBtn.setOnAction(e -> handleImageUpload(uploadBtn.getScene().getWindow()));

        VBox imgRight = new VBox(8, imgPathLbl, uploadBtn);
        imgRight.setAlignment(Pos.CENTER_LEFT);
        HBox imgRow = new HBox(16, imgBox, imgRight);
        imgRow.setAlignment(Pos.CENTER_LEFT);

        Button clearBtn = new Button("Clear");
        clearBtn.getStyleClass().add("secondary-btn");
        clearBtn.setOnAction(e -> clearForm());

        Button saveBtn = new Button("Save Item");
        saveBtn.getStyleClass().add("primary-btn");
        saveBtn.setOnAction(e -> saveMenuItem());
        HBox.setHgrow(saveBtn, Priority.ALWAYS);
        saveBtn.setMaxWidth(Double.MAX_VALUE);

        HBox btnRow = new HBox(10, clearBtn, saveBtn);
        btnRow.setAlignment(Pos.CENTER_LEFT);

        VBox form = new VBox(12,
                formTitleLbl,
                nameLbl, nameField,
                catLbl,  categoryBox,
                priceLbl, priceField,
                descLbl, descField,
                imgLbl, imgRow,
                new Region() {{ setMinHeight(8); }},
                btnRow);
        form.setPadding(new Insets(16));
        form.getStyleClass().add("form-panel");

        ScrollPane sp = new ScrollPane(form);
        sp.setFitToWidth(true);
        sp.getStyleClass().add("admin-scroll");

        VBox wrapper = new VBox(sp);
        VBox.setVgrow(sp, Priority.ALWAYS);
        return wrapper;
    }

    private void handleImageUpload(javafx.stage.Window owner) {
        FileChooser fc = new FileChooser();
        fc.setTitle("Choose Food Image");
        fc.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg", "*.gif", "*.webp"));
        File file = fc.showOpenDialog(owner);
        if (file == null) return;
        selectedImagePath = file.getAbsolutePath();
        imgPathLbl.setText(file.getName());
        try (FileInputStream fis = new FileInputStream(file)) {
            imgPreview.setImage(new Image(fis, 180, 120, false, true));
        } catch (IOException e) {
            imgPathLbl.setText("Failed to load image");
        }
    }

    private void clearForm() {
        nameField.clear(); priceField.clear(); descField.clear();
        categoryBox.setValue("Mains");
        imgPreview.setImage(null);
        imgPathLbl.setText("No image selected");
        selectedImagePath = null;
        formTitleLbl.setText("Add New Item");
    }

    private void saveMenuItem() {
        String name     = nameField.getText().trim();
        String cat      = categoryBox.getValue();
        String priceStr = priceField.getText().trim();

        if (name.isEmpty())     { showAlert("Name is required."); return; }
        if (priceStr.isEmpty()) { showAlert("Price is required."); return; }

        double price;
        try { price = Double.parseDouble(priceStr); }
        catch (NumberFormatException e) { showAlert("Price must be a number (e.g. 9.99)"); return; }

        JsonObject req = new JsonObject();
        req.addProperty("type",            "ADD_MENU_ITEM");
        req.addProperty("itemName",        name);
        req.addProperty("itemCategory",    cat);
        req.addProperty("itemPrice",       price);
        req.addProperty("itemDescription", descField.getText().trim());
        if (selectedImagePath != null) req.addProperty("itemImagePath", selectedImagePath);

        server.send(req, resp -> Platform.runLater(() -> {
            if (resp.has("success") && resp.get("success").getAsBoolean()) {
                JsonObject data = resp.getAsJsonObject("data");
                if (data != null) menuItems.add(data);
                populateMenuList();
                clearForm();
                showToast("Item saved: " + name);
            } else {
                String err = resp.has("error") ? resp.get("error").getAsString() : "Save failed";
                showAlert(err);
            }
        }));
    }

    private void sendToggle(String itemId, boolean available) {
        JsonObject req = new JsonObject();
        req.addProperty("type",      "TOGGLE_ITEM");
        req.addProperty("itemId",    itemId);
        req.addProperty("available", available);
        server.send(req, null);
    }

    private VBox buildOrdersPanel() {
        ToggleGroup tg = new ToggleGroup();
        ToggleButton[] filters = {
            filterBtn("All",        "ALL",       tg),
            filterBtn("Received",   "RECEIVED",  tg),
            filterBtn("Preparing",  "PREPARING", tg),
            filterBtn("Ready",      "READY",     tg),
            filterBtn("Completed",  "COMPLETED", tg),
            filterBtn("Cancelled",  "CANCELLED", tg)
        };
        filters[0].setSelected(true);
        HBox filterBar = new HBox(6, filters);
        filterBar.setAlignment(Pos.CENTER_LEFT);
        filterBar.setPadding(new Insets(12, 16, 4, 16));

        orderCountLbl = new Label("Loading orders\u2026");
        orderCountLbl.getStyleClass().add("orders-count-lbl");

        Button refreshBtn = new Button("\u21BB  Refresh");
        refreshBtn.getStyleClass().add("secondary-btn");
        refreshBtn.setOnAction(e -> loadOrdersFromServer());

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        HBox topBar = new HBox(12, orderCountLbl, sp, refreshBtn);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(12, 16, 0, 16));

        ordersBox = new VBox(10);
        ordersBox.setPadding(new Insets(12, 16, 16, 16));

        ScrollPane scroll = new ScrollPane(ordersBox);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("admin-scroll");
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox panel = new VBox(0, topBar, filterBar, scroll);
        panel.getStyleClass().add("orders-panel");
        return panel;
    }

    private ToggleButton filterBtn(String label, String code, ToggleGroup tg) {
        ToggleButton btn = new ToggleButton(label);
        btn.setToggleGroup(tg);
        btn.getStyleClass().add("order-filter-btn");
        btn.selectedProperty().addListener((obs, o, n) -> {
            if (n) { orderFilter = code; populateOrdersList(); }
        });
        return btn;
    }

    private void populateOrdersList() {
        ordersBox.getChildren().clear();
        List<JsonObject> filtered = orders.stream()
                .filter(o -> {
                    if ("ALL".equals(orderFilter)) return true;
                    String s = o.has("status") ? o.get("status").getAsString() : "";
                    return orderFilter.equalsIgnoreCase(s);
                })
                .sorted(Comparator.comparing(
                        o -> o.has("createdAt") ? o.get("createdAt").getAsString() : "",
                        Comparator.reverseOrder()))
                .toList();

        int total = orders.size();
        int shown = filtered.size();
        orderCountLbl.setText(total + " order" + (total == 1 ? "" : "s") +
                (shown < total ? "  ·  showing " + shown : ""));

        if (filtered.isEmpty()) {
            Label empty = new Label(orders.isEmpty()
                    ? "No orders yet — place one from the customer app."
                    : "No orders match the selected filter.");
            empty.getStyleClass().add("empty-list-msg");
            ordersBox.getChildren().add(empty);
            return;
        }
        for (JsonObject order : filtered) {
            ordersBox.getChildren().add(buildOrderCard(order));
        }
    }

    private VBox buildOrderCard(JsonObject order) {
        String orderId  = order.has("orderId")      ? order.get("orderId").getAsString()      : "—";
        int    tableNum = order.has("tableNumber")   ? order.get("tableNumber").getAsInt()      : 0;
        String status   = order.has("status")        ? order.get("status").getAsString()        : "UNKNOWN";
        double total    = order.has("total")         ? order.get("total").getAsDouble()         : 0;
        String created  = order.has("createdAt")     ? order.get("createdAt").getAsString()     : "";
        String updated  = order.has("updatedAt")     ? order.get("updatedAt").getAsString()     : "";

        String shortId = orderId.length() > 8 ? orderId.substring(0, 8).toUpperCase() : orderId.toUpperCase();

        Label idLbl = new Label("#" + shortId);
        idLbl.getStyleClass().add("order-card-id");

        Label tableLbl = new Label("Table " + tableNum);
        tableLbl.getStyleClass().add("order-card-table");

        Label timeLbl = new Label(formatTime(created));
        timeLbl.getStyleClass().add("order-card-time");

        Label statusBadge = new Label(statusLabel(status));
        statusBadge.getStyleClass().addAll("order-status-badge", statusBadgeClass(status));

        Region idSp = new Region();
        HBox.setHgrow(idSp, Priority.ALWAYS);
        HBox topRow = new HBox(10, idLbl, tableLbl, idSp, timeLbl, statusBadge);
        topRow.setAlignment(Pos.CENTER_LEFT);

        VBox itemsBox = new VBox(3);
        if (order.has("items") && order.get("items").isJsonArray()) {
            JsonArray items = order.getAsJsonArray("items");
            for (JsonElement el : items) {
                JsonObject it = el.getAsJsonObject();
                String iName = it.has("menuItemName") ? it.get("menuItemName").getAsString()
                             : it.has("name")         ? it.get("name").getAsString() : "Item";
                int qty = it.has("quantity") ? it.get("quantity").getAsInt() : 1;
                double up = it.has("unitPrice") ? it.get("unitPrice").getAsDouble()
                          : it.has("price")     ? it.get("price").getAsDouble() : 0;
                String notes = it.has("notes") && !it.get("notes").getAsString().isBlank()
                             ? "  — " + it.get("notes").getAsString() : "";
                Label il = new Label(qty + "\u00D7  " + iName +
                        "  \u00B7  $" + String.format("%.2f", up * qty) + notes);
                il.getStyleClass().add("order-item-line");
                itemsBox.getChildren().add(il);
            }
        }

        Label totalLbl = new Label("Total  $" + String.format("%.2f", total));
        totalLbl.getStyleClass().add("order-card-total");

        String updText = updated.isBlank() ? "" : "Last updated: " + formatTime(updated);
        Label updLbl = new Label(updText);
        updLbl.getStyleClass().add("order-card-time");

        Region bot = new Region();
        HBox.setHgrow(bot, Priority.ALWAYS);
        HBox bottomRow = new HBox(10, updLbl, bot, totalLbl);
        bottomRow.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(8, topRow, itemsBox, bottomRow);
        card.getStyleClass().addAll("order-card-admin", "order-card-" + status.toLowerCase());
        card.setPadding(new Insets(14, 16, 14, 16));
        return card;
    }

    private void loadMenuFromServer() {
        JsonObject req = new JsonObject();
        req.addProperty("type", "GET_MENU");
        server.send(req, resp -> Platform.runLater(() -> {
            menuItems.clear();
            if (resp.has("data") && resp.get("data").isJsonArray()) {
                for (JsonElement el : resp.getAsJsonArray("data"))
                    menuItems.add(el.getAsJsonObject());
            }
            populateMenuList();
            showToast("Loaded " + menuItems.size() + " menu items");
        }));
    }

    private void loadOrdersFromServer() {
        JsonObject req = new JsonObject();
        req.addProperty("type", "GET_ORDERS");
        server.send(req, resp -> Platform.runLater(() -> {
            orders.clear();
            if (resp.has("data") && resp.get("data").isJsonArray()) {
                for (JsonElement el : resp.getAsJsonArray("data"))
                    orders.add(el.getAsJsonObject());
            }
            populateOrdersList();
        }));
    }

    private void onConnectionState(AdminServerConnection.State state) {
        switch (state) {
            case CONNECTED -> {
                serverStatusLbl.setText("\u25CF Online");
                serverStatusLbl.getStyleClass().setAll("server-status", "status-connected");
                loadMenuFromServer();
                loadOrdersFromServer();
            }
            case CONNECTING -> {
                serverStatusLbl.setText("\u25CF Connecting\u2026");
                serverStatusLbl.getStyleClass().setAll("server-status", "status-connecting");
            }
            case ERROR, DISCONNECTED -> {
                serverStatusLbl.setText("\u25CF Offline");
                serverStatusLbl.getStyleClass().setAll("server-status", "status-offline");
            }
        }
    }

    private void onBroadcast(JsonObject msg) {
        String type = msg.has("broadcastType") ? msg.get("broadcastType").getAsString() : "";
        switch (type) {
            case "NEW_ORDER" -> {
                JsonObject data = msg.has("data") ? msg.getAsJsonObject("data") : null;
                if (data != null) {
                    orders.add(0, data);
                    populateOrdersList();
                }
            }
            case "ORDER_UPDATE" -> {
                JsonObject data = msg.has("data") ? msg.getAsJsonObject("data") : null;
                if (data == null || !data.has("orderId")) return;
                String uid = data.get("orderId").getAsString();
                for (int i = 0; i < orders.size(); i++) {
                    if (orders.get(i).has("orderId") &&
                        orders.get(i).get("orderId").getAsString().equals(uid)) {
                        orders.set(i, data);
                        break;
                    }
                }
                populateOrdersList();
            }
            case "MENU_UPDATED", "MENU_DELETED" -> loadMenuFromServer();
        }
    }

    private void showAlert(String msg) {
        Alert a = new Alert(Alert.AlertType.WARNING, msg, ButtonType.OK);
        a.setHeaderText(null);
        a.setTitle("Validation");
        a.showAndWait();
    }

    private void showToast(String msg) {
        System.out.println("[Admin] " + msg);
    }

    private String emojiFor(String category) {
        return switch (category) {
            case "Mains"    -> "\uD83C\uDF54";
            case "Starters" -> "\uD83E\uDD57";
            case "Desserts" -> "\uD83C\uDF70";
            case "Drinks"   -> "\uD83E\uDD64";
            default         -> "\uD83C\uDF7D\uFE0F";
        };
    }

    private String catClass(String cat) {
        return switch (cat) {
            case "Mains"    -> "cat-mains";
            case "Starters" -> "cat-starters";
            case "Desserts" -> "cat-desserts";
            case "Drinks"   -> "cat-drinks";
            default         -> "cat-default";
        };
    }

    private String statusLabel(String status) {
        return switch (status) {
            case "RECEIVED"  -> "\u25CF  Received";
            case "PREPARING" -> "\uD83D\uDD25  Preparing";
            case "READY"     -> "\u2705  Ready";
            case "COMPLETED" -> "\u2713  Completed";
            case "CANCELLED" -> "\u2716  Cancelled";
            default          -> status;
        };
    }

    private String statusBadgeClass(String status) {
        return switch (status) {
            case "RECEIVED"  -> "badge-received";
            case "PREPARING" -> "badge-preparing";
            case "READY"     -> "badge-ready";
            case "COMPLETED" -> "badge-completed";
            case "CANCELLED" -> "badge-cancelled";
            default          -> "badge-default";
        };
    }

    private String formatTime(String iso) {
        if (iso == null || iso.isBlank()) return "";
        int tIdx = iso.indexOf(' ');
        if (tIdx < 0) return iso;
        String timePart = iso.substring(tIdx + 1);
        int    lastColon = timePart.lastIndexOf(':');
        return lastColon > 0 ? timePart.substring(0, lastColon) : timePart;
    }

}
