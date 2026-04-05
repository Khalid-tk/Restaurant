package com.restaurant.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.restaurant.model.MenuItem;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextAlignment;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.File;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import javafx.application.Platform;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class CustomerController {

    private static final String RESTAURANT_NAME = "The Gradle Grill";
    private static final int    CART_PANEL_WIDTH = 344;

    private static final Map<String, String> EMOJIS = Map.of(
            "B1",  "🍔", "B2",  "🍔",
            "P1",  "🍕", "P2",  "🍕",
            "S1",  "🥗", "S2",  "🍲",
            "D1",  "🍰", "D2",  "🍦",
            "DR1", "🥤", "DR2", "🍊");

    
    private static final Map<String, String> FOOD_IMAGES = Map.of(
            "B1",  "/images/burger.png",
            "B2",  "/images/cheese burger.png",
            "P1",  "/images/magherita.png",
            "P2",  "/images/pepperoni.png",
            "S1",  "/images/Caesar.png",
            "S2",  "/images/Tomato basil.png",
            "D1",  "/images/chocolate lava.png",
            "D2",  "/images/icecream.png",
            "DR1", "/images/cola.png",
            "DR2", "/images/orange juice.png");

    private final List<MenuItem> menuItems = new ArrayList<>();

    private final List<CartItem> cart = new ArrayList<>();
    private String currentCategory = "All";
    private int    tableNumber      = 1;
    private String activeOrderId    = null;

    private StackPane  stackRoot;
    private FlowPane   menuGrid;
    private TextField  searchField;
    private VBox       cartItemsBox;
    private Label      cartTotalLbl;
    private Label      cartCountBadge;
    private VBox       cartEmptyNode;
    private Button     placeOrderBtn;
    private Label      serverStatusLbl;
    private Label      orderStatusLbl;
    private final List<Button> catButtons = new ArrayList<>();
    private VBox categoryBarHost;

    private final ServerConnection server = new ServerConnection();

    public void start(Stage stage) {
        VBox leftPanel  = buildLeftPanel();
        VBox rightPanel = buildCartPanel();

        HBox content = new HBox(leftPanel, rightPanel);
        HBox.setHgrow(leftPanel, Priority.ALWAYS);

        BorderPane main = new BorderPane();
        main.getStyleClass().add("main-layout");
        main.setTop(buildHeader());
        main.setCenter(content);

        VBox sidebar = buildTabletSidebar();
        BorderPane shell = new BorderPane();
        shell.getStyleClass().add("tablet-shell");
        shell.setLeft(sidebar);
        shell.setCenter(main);

        stackRoot = new StackPane(shell);
        stackRoot.getStyleClass().add("scene-root");

        Scene scene = new Scene(stackRoot);
        scene.getStylesheets().add(getClass().getResource("/tablet-theme.css").toExternalForm());

        stage.setTitle(RESTAURANT_NAME + " — Order");
        stage.setMaximized(true);
        stage.setFullScreen(true);
        stage.setScene(scene);
        stage.show();

        server.setStateListener(this::onConnectionStateChanged);
        server.setBroadcastListener(this::onBroadcast);
        server.connect();
        stage.setOnCloseRequest(e -> server.disconnect());
    }

    private VBox buildTabletSidebar() {
        Label brand = new Label("GG");
        brand.getStyleClass().add("sidebar-brand");
        Label navMenu = new Label("Menu");
        navMenu.getStyleClass().addAll("sidebar-nav", "sidebar-nav-active");
        Label navCart = new Label("Cart");
        navCart.getStyleClass().add("sidebar-nav");
        Region grow = new Region();
        VBox.setVgrow(grow, Priority.ALWAYS);
        Label hint = new Label("Self\norder");
        hint.getStyleClass().add("sidebar-hint");
        VBox side = new VBox(18, brand, navMenu, navCart, grow, hint);
        side.getStyleClass().add("tablet-sidebar");
        side.setPadding(new Insets(20, 14, 20, 14));
        return side;
    }

    private HBox buildHeader() {
        Label dotLbl = new Label("●");
        dotLbl.getStyleClass().add("header-brand-dot");

        Label nameLbl = new Label(RESTAURANT_NAME);
        nameLbl.getStyleClass().add("header-brand");

        HBox brandBox = new HBox(7, dotLbl, nameLbl);
        brandBox.setAlignment(Pos.CENTER_LEFT);

        searchField = new TextField();
        searchField.setPromptText("Search menu…");
        searchField.getStyleClass().add("search-field");
        searchField.setMaxWidth(280);
        searchField.textProperty().addListener((obs, o, n) -> rebuildMenuGrid());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        serverStatusLbl = new Label("● Connecting…");
        serverStatusLbl.getStyleClass().addAll("server-status", "status-connecting");
        serverStatusLbl.setOnMouseClicked(e -> {
            if (server.getState() != ServerConnection.State.CONNECTED) server.connect();
        });

        Label tableLbl = new Label("Table");
        tableLbl.getStyleClass().add("header-label");

        Spinner<Integer> tableSpinner = new Spinner<>(1, 20, 1);
        tableSpinner.setEditable(true);
        tableSpinner.setPrefWidth(72);
        tableSpinner.getStyleClass().add("table-spinner");
        tableSpinner.valueProperty().addListener((obs, o, n) -> tableNumber = n);

        Label clockLbl = new Label();
        clockLbl.getStyleClass().add("header-clock");
        startClock(clockLbl);

        HBox header = new HBox(0, brandBox, searchField, spacer,
                serverStatusLbl, tableLbl, tableSpinner, clockLbl);
        header.getStyleClass().add("header-bar");
        header.setAlignment(Pos.CENTER_LEFT);
        HBox.setMargin(searchField, new Insets(0, 0, 0, 24));
        HBox.setMargin(serverStatusLbl, new Insets(0, 6, 0, 0));
        HBox.setMargin(tableLbl, new Insets(0, 6, 0, 0));
        HBox.setMargin(tableSpinner, new Insets(0, 14, 0, 0));
        return header;
    }

    private void startClock(Label lbl) {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("HH:mm");
        lbl.setText(LocalTime.now().format(fmt));
        Timeline tl = new Timeline(new KeyFrame(Duration.seconds(30),
                e -> lbl.setText(LocalTime.now().format(fmt))));
        tl.setCycleCount(Timeline.INDEFINITE);
        tl.play();
    }

    private VBox buildLeftPanel() {
        menuGrid = new FlowPane();
        menuGrid.getStyleClass().add("menu-grid");
        menuGrid.setHgap(18);
        menuGrid.setVgap(20);
        menuGrid.setPadding(new Insets(22, 22, 22, 22));
        rebuildMenuGrid();

        ScrollPane scroll = new ScrollPane(menuGrid);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("menu-scroll");
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        categoryBarHost = new VBox();
        rebuildCategoryBar();

        VBox panel = new VBox(categoryBarHost, scroll);
        panel.getStyleClass().add("menu-area");
        return panel;
    }

    private List<String> categoryList() {
        Set<String> set = new LinkedHashSet<>();
        set.add("All");
        for (MenuItem m : menuItems) set.add(m.getCategory());
        return List.copyOf(set);
    }

    private void rebuildCategoryBar() {
        catButtons.clear();
        HBox bar = new HBox(8);
        bar.getStyleClass().add("category-bar");
        for (String cat : categoryList()) {
            Button btn = new Button(cat);
            btn.getStyleClass().add("category-chip");
            if (cat.equals(currentCategory)) btn.getStyleClass().add("category-chip-active");
            btn.setOnAction(e -> selectCategory(cat, btn));
            catButtons.add(btn);
            bar.getChildren().add(btn);
        }
        categoryBarHost.getChildren().setAll(bar);
    }

    private void selectCategory(String cat, Button active) {
        currentCategory = cat;
        catButtons.forEach(b -> b.getStyleClass().remove("category-chip-active"));
        active.getStyleClass().add("category-chip-active");

        FadeTransition out = new FadeTransition(Duration.millis(70), menuGrid);
        out.setToValue(0.25);
        out.setOnFinished(e -> {
            rebuildMenuGrid();
            FadeTransition in = new FadeTransition(Duration.millis(110), menuGrid);
            in.setFromValue(0.25);
            in.setToValue(1.0);
            in.play();
        });
        out.play();
    }

    private void rebuildMenuGrid() {
        menuGrid.getChildren().clear();
        String q = searchField == null ? "" : searchField.getText().trim().toLowerCase();

        List<MenuItem> filtered = menuItems.stream()
            .filter(MenuItem::isAvailable)
            .filter(m -> currentCategory.equals("All") || m.getCategory().equals(currentCategory))
            .filter(m -> q.isEmpty()
                    || m.getName().toLowerCase().contains(q)
                    || m.getDescription().toLowerCase().contains(q))
            .toList();

        if (filtered.isEmpty()) {
            Label none = new Label(q.isEmpty() ? "No items in this category." : "No results for \"" + q + "\".");
            none.getStyleClass().add("empty-search-msg");
            menuGrid.getChildren().add(none);
        } else {
            filtered.stream().map(this::buildMenuCard).forEach(menuGrid.getChildren()::add);
        }
    }

    private VBox buildMenuCard(MenuItem item) {
        final javafx.scene.Node imgContent = resolveCardImage(item);
        Region gradient = new Region();
        gradient.getStyleClass().add("card-img-gradient");
        gradient.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        gradient.setMouseTransparent(true);

        StackPane imgArea = new StackPane(imgContent, gradient);
        imgArea.getStyleClass().add("card-img-area");
        imgArea.setMaxWidth(Double.MAX_VALUE);

        Label badge = new Label(item.getCategory());
        badge.getStyleClass().addAll("cat-badge", catBadgeClass(item.getCategory()));
        StackPane.setAlignment(badge, Pos.TOP_LEFT);
        StackPane.setMargin(badge, new Insets(10, 0, 0, 12));

        StackPane imgWithBadge = new StackPane(imgArea, badge);

        Label nameLbl = new Label(item.getName());
        nameLbl.getStyleClass().add("card-name");
        nameLbl.setWrapText(true);

        Label descLbl = new Label(item.getDescription());
        descLbl.getStyleClass().add("card-desc");
        descLbl.setWrapText(true);
        descLbl.setMaxHeight(34);

        VBox body = new VBox(4, nameLbl, descLbl);
        body.getStyleClass().add("card-body");
        VBox.setVgrow(body, Priority.ALWAYS);

        Label priceLbl = new Label(String.format("$%.2f", item.getPrice()));
        priceLbl.getStyleClass().add("card-price");

        Region footerSpacer = new Region();
        HBox.setHgrow(footerSpacer, Priority.ALWAYS);

        Button addBtn = new Button("+");
        addBtn.getStyleClass().add("add-btn");
        addBtn.setOnAction(e -> addToCart(item));

        HBox footer = new HBox(priceLbl, footerSpacer, addBtn);
        footer.getStyleClass().add("card-footer");
        footer.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(imgWithBadge, body, footer);
        card.getStyleClass().add("menu-card");
        card.setPrefWidth(220);

        card.setOnMouseEntered(e -> new Timeline(new KeyFrame(Duration.millis(190),
                new KeyValue(card.scaleXProperty(),    1.040, Interpolator.EASE_OUT),
                new KeyValue(card.scaleYProperty(),    1.040, Interpolator.EASE_OUT),
                new KeyValue(card.translateYProperty(), -5.0, Interpolator.EASE_OUT)
        )).play());
        card.setOnMouseExited(e -> new Timeline(new KeyFrame(Duration.millis(160),
                new KeyValue(card.scaleXProperty(),    1.000, Interpolator.EASE_IN),
                new KeyValue(card.scaleYProperty(),    1.000, Interpolator.EASE_IN),
                new KeyValue(card.translateYProperty(),  0.0, Interpolator.EASE_IN)
        )).play());

        return card;
    }

    private javafx.scene.Node resolveCardImage(MenuItem item) {
        String serverImg = item.getImagePath();
        if (serverImg != null && !serverImg.isBlank()) {
            File f = new File(serverImg);
            if (f.isFile()) {
                return backgroundImageRegion(f.toURI().toString().replace("'", "\\'"));
            }
        }
        String bundled = FOOD_IMAGES.get(item.getId());
        if (bundled != null) {
            var url = getClass().getResource(bundled);
            if (url != null) {
                return backgroundImageRegion(url.toExternalForm().replace("'", "\\'"));
            }
        }
        return makeGeneratedView(item);
    }

    private Region backgroundImageRegion(String url) {
        Region photo = new Region();
        photo.setMinHeight(148);
        photo.setPrefHeight(148);
        photo.setMaxSize(Double.MAX_VALUE, 148);
        photo.setStyle(
                "-fx-background-image: url('" + url + "');" +
                "-fx-background-size: cover;" +
                "-fx-background-position: center center;" +
                "-fx-background-repeat: no-repeat;" +
                "-fx-background-radius: 16 16 0 0;"
        );
        return photo;
    }

    private ImageView makeGeneratedView(MenuItem item) {
        javafx.scene.image.Image img =
                ImageGenerator.forItem(item.getId(), item.getCategory(), item.getName());
        ImageView iv = new ImageView(img);
        iv.setFitWidth(220);
        iv.setFitHeight(148);
        iv.setPreserveRatio(false);
        iv.setSmooth(true);
        return iv;
    }

    private String catBadgeClass(String cat) {
        return switch (cat) {
            case "Starters" -> "badge-starters";
            case "Mains"    -> "badge-mains";
            case "Desserts" -> "badge-desserts";
            case "Drinks"   -> "badge-drinks";
            default         -> "badge-default";
        };
    }

    private VBox buildCartPanel() {
        Label titleLbl = new Label("Your Order");
        titleLbl.getStyleClass().add("cart-title");

        cartCountBadge = new Label("0");
        cartCountBadge.getStyleClass().add("cart-badge");
        cartCountBadge.setVisible(false);

        HBox hdr = new HBox(10, titleLbl, cartCountBadge);
        hdr.getStyleClass().add("cart-header");
        hdr.setAlignment(Pos.CENTER_LEFT);

        Label emptyIcon  = new Label("🛒");
        emptyIcon.getStyleClass().add("cart-empty-icon");

        Label emptyTitle = new Label("Your cart is empty");
        emptyTitle.getStyleClass().add("cart-empty-title");

        Label emptyHint  = new Label("Tap  +  on any item to\nadd it to your order");
        emptyHint.getStyleClass().add("cart-empty-hint");
        emptyHint.setWrapText(true);
        emptyHint.setTextAlignment(TextAlignment.CENTER);

        cartEmptyNode = new VBox(8, emptyIcon, emptyTitle, emptyHint);
        cartEmptyNode.getStyleClass().add("cart-empty");
        cartEmptyNode.setAlignment(Pos.CENTER);
        cartEmptyNode.setMaxWidth(Double.MAX_VALUE);

        cartItemsBox = new VBox(0);
        cartItemsBox.getStyleClass().add("cart-items");
        cartItemsBox.getChildren().add(cartEmptyNode);

        ScrollPane scroll = new ScrollPane(cartItemsBox);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("cart-scroll");
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        Region div = new Region();
        div.getStyleClass().add("cart-divider");
        div.setMaxWidth(Double.MAX_VALUE);

        Label totalTag = new Label("Order total");
        totalTag.getStyleClass().add("cart-total-label");
        HBox.setHgrow(totalTag, Priority.ALWAYS);

        cartTotalLbl = new Label("$0.00");
        cartTotalLbl.getStyleClass().add("cart-total-amount");

        HBox totalRow = new HBox(totalTag, cartTotalLbl);
        totalRow.getStyleClass().add("cart-total-row");
        totalRow.setAlignment(Pos.CENTER_LEFT);

        placeOrderBtn = new Button("Place Order");
        placeOrderBtn.getStyleClass().add("place-order-btn");
        placeOrderBtn.setMaxWidth(Double.MAX_VALUE);
        placeOrderBtn.setDisable(true);
        placeOrderBtn.setOnAction(e -> placeOrder());

        orderStatusLbl = new Label();
        orderStatusLbl.getStyleClass().add("order-status-tracker");
        orderStatusLbl.setWrapText(true);
        orderStatusLbl.setMaxWidth(Double.MAX_VALUE);
        orderStatusLbl.setVisible(false);
        orderStatusLbl.setManaged(false);

        VBox footer = new VBox(12, div, totalRow, placeOrderBtn, orderStatusLbl);
        footer.getStyleClass().add("cart-footer");

        VBox panel = new VBox(hdr, scroll, footer);
        panel.getStyleClass().add("cart-panel");
        panel.setPrefWidth(CART_PANEL_WIDTH);
        panel.setMaxWidth(CART_PANEL_WIDTH);
        panel.setMinWidth(CART_PANEL_WIDTH);
        return panel;
    }

    private HBox buildCartRow(CartItem ci) {
        Label emojiLbl = new Label(EMOJIS.getOrDefault(ci.menuItem.getId(), "🍽"));
        emojiLbl.getStyleClass().add("cart-row-emoji");

        Label nameLbl = new Label(ci.menuItem.getName());
        nameLbl.getStyleClass().add("cart-row-name");
        nameLbl.setWrapText(true);

        Button minusBtn = new Button("−");
        minusBtn.getStyleClass().add("qty-btn");
        minusBtn.setOnAction(e -> changeQty(ci, -1));

        Label qtyLbl = new Label(String.valueOf(ci.quantity));
        qtyLbl.getStyleClass().add("qty-label");

        Button plusBtn = new Button("+");
        plusBtn.getStyleClass().add("qty-btn");
        plusBtn.setOnAction(e -> changeQty(ci, +1));

        HBox qtyBox = new HBox(4, minusBtn, qtyLbl, plusBtn);
        qtyBox.setAlignment(Pos.CENTER_LEFT);

        TextField noteField = new TextField(ci.notes);
        noteField.setPromptText("Custom note…");
        noteField.getStyleClass().add("cart-note-field");
        noteField.textProperty().addListener((obs, o, n) -> ci.notes = n != null ? n.strip() : "");

        VBox info = new VBox(3, nameLbl, qtyBox, noteField);
        HBox.setHgrow(info, Priority.ALWAYS);

        Label priceLbl = new Label(String.format("$%.2f", ci.subtotal()));
        priceLbl.getStyleClass().add("cart-row-price");

        Button removeBtn = new Button("×");
        removeBtn.getStyleClass().add("cart-remove-btn");
        removeBtn.setOnAction(e -> removeFromCart(ci));

        VBox priceCol = new VBox(2, priceLbl, removeBtn);
        priceCol.setAlignment(Pos.TOP_RIGHT);

        HBox row = new HBox(11, emojiLbl, info, priceCol);
        row.getStyleClass().add("cart-row");
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private void addToCart(MenuItem item) {
        for (CartItem ci : cart) {
            if (ci.menuItem.equals(item) && ci.notes.isBlank()) {
                ci.quantity++;
                refreshCart();
                showToast("+" + item.getName());
                return;
            }
        }
        cart.add(new CartItem(item));
        refreshCart();
        showToast("Added  " + EMOJIS.getOrDefault(item.getId(), "") + "  " + item.getName());
    }

    private void changeQty(CartItem ci, int delta) {
        ci.quantity += delta;
        if (ci.quantity <= 0) cart.remove(ci);
        refreshCart();
    }

    private void removeFromCart(CartItem ci) { cart.remove(ci); refreshCart(); }

    private void refreshCart() {
        cartItemsBox.getChildren().clear();
        if (cart.isEmpty()) {
            cartItemsBox.getChildren().add(cartEmptyNode);
            cartCountBadge.setVisible(false);
            cartTotalLbl.setText("$0.00");
            placeOrderBtn.setDisable(true);
            return;
        }
        cart.forEach(ci -> cartItemsBox.getChildren().add(buildCartRow(ci)));
        int units = cart.stream().mapToInt(ci -> ci.quantity).sum();
        cartCountBadge.setText(String.valueOf(units));
        cartCountBadge.setVisible(true);
        cartTotalLbl.setText(String.format("$%.2f", cart.stream().mapToDouble(CartItem::subtotal).sum()));
        placeOrderBtn.setDisable(false);
    }

    private void placeOrder() {
        if (cart.isEmpty()) return;
        placeOrderBtn.setDisable(true);
        placeOrderBtn.setText("Sending…");

        List<ServerConnection.OrderLineItem> items = cart.stream()
            .map(ci -> new ServerConnection.OrderLineItem(ci.menuItem.getId(), ci.quantity, ci.notes))
            .toList();

        server.placeOrder(tableNumber, items,
            result -> {
                activeOrderId = result.orderId();
                cart.clear();
                refreshCart();
                resetOrderBtn();
                showOrderStatus("RECEIVED");
                showConfirmation(result.orderId(), result.total());
            },
            err -> {
                resetOrderBtn();
                showToast("⚠  " + err);
            });
    }

    private void resetOrderBtn() {
        placeOrderBtn.setText("Place Order");
        placeOrderBtn.setDisable(cart.isEmpty());
    }

    private void showOrderStatus(String status) {
        String icon = switch (status) {
            case "RECEIVED"  -> "🕐";
            case "PREPARING" -> "🔥";
            case "READY"     -> "✅";
            case "COMPLETED" -> "🎉";
            default          -> "⏳";
        };
        String label = status.charAt(0) + status.substring(1).toLowerCase();
        orderStatusLbl.setText(icon + "  Order #" + activeOrderId + " — " + label);
        orderStatusLbl.setVisible(true);
        orderStatusLbl.setManaged(true);
        orderStatusLbl.getStyleClass().setAll("order-status-tracker",
                "order-status-" + status.toLowerCase());
        if ("COMPLETED".equals(status)) {
            PauseTransition hide = new PauseTransition(Duration.seconds(8));
            hide.setOnFinished(e -> {
                orderStatusLbl.setVisible(false);
                orderStatusLbl.setManaged(false);
                activeOrderId = null;
            });
            hide.play();
        }
    }

    private void loadMenuFromServer() {
        server.getMenu(arr -> Platform.runLater(() -> {
            menuItems.clear();
            for (JsonElement el : arr) {
                JsonObject o = el.getAsJsonObject();
                String id = o.get("id").getAsString();
                String name = o.get("name").getAsString();
                String cat = o.has("category") ? o.get("category").getAsString() : "Mains";
                double price = o.has("price") ? o.get("price").getAsDouble() : 0;
                String desc = o.has("description") && !o.get("description").isJsonNull()
                        ? o.get("description").getAsString() : "";
                MenuItem m = new MenuItem(id, name, desc, price, cat);
                if (o.has("available") && !o.get("available").isJsonNull())
                    m.setAvailable(o.get("available").getAsBoolean());
                if (o.has("imagePath") && !o.get("imagePath").isJsonNull()) {
                    String p = o.get("imagePath").getAsString();
                    if (p != null && !p.isBlank()) m.setImagePath(p);
                }
                menuItems.add(m);
            }
            if (!categoryList().contains(currentCategory)) currentCategory = "All";
            rebuildCategoryBar();
            rebuildMenuGrid();
        }), err -> Platform.runLater(() -> showToast("⚠ Menu: " + err)));
    }

    private void onBroadcast(JsonObject msg) {
        String type = msg.has("broadcastType") ? msg.get("broadcastType").getAsString() : "";
        if ("MENU_UPDATED".equals(type) || "MENU_DELETED".equals(type)) {
            loadMenuFromServer();
            return;
        }
        if ("ORDER_UPDATE".equals(type) && activeOrderId != null) {
            JsonObject data = msg.getAsJsonObject("data");
            if (data != null && activeOrderId.equals(
                    data.has("orderId") ? data.get("orderId").getAsString() : "")) {
                String s = data.get("status").getAsString();
                showOrderStatus(s);
                if ("READY".equals(s))
                    showToast("✅  Your order is ready at table " + tableNumber + "!");
            }
        }
    }

    private void onConnectionStateChanged(ServerConnection.State state) {
        switch (state) {
            case CONNECTED    -> { serverStatusLbl.setText("● Online");
                                   serverStatusLbl.getStyleClass().setAll("server-status", "status-connected");
                                   loadMenuFromServer(); }
            case CONNECTING   -> { serverStatusLbl.setText("● Connecting…");
                                   serverStatusLbl.getStyleClass().setAll("server-status", "status-connecting"); }
            case ERROR, DISCONNECTED -> {
                serverStatusLbl.setText("● Offline — tap to retry");
                serverStatusLbl.getStyleClass().setAll("server-status", "status-offline"); }
        }
    }

    private void showConfirmation(String orderId, double total) {
        Label checkLbl  = new Label("✓");
        checkLbl.getStyleClass().add("confirm-check");

        Label titleLbl  = new Label("Order Placed!");
        titleLbl.getStyleClass().add("confirm-title");

        Label detailLbl = new Label(
                "Order  #" + orderId + "\nTable " + tableNumber + "  ·  Total  $" +
                String.format("%.2f", total));
        detailLbl.getStyleClass().add("confirm-detail");
        detailLbl.setTextAlignment(TextAlignment.CENTER);
        detailLbl.setWrapText(true);

        Label hintLbl   = new Label("We'll notify you when it's ready.");
        hintLbl.getStyleClass().add("confirm-hint");

        Button doneBtn  = new Button("Great, thanks!");
        doneBtn.getStyleClass().add("confirm-done-btn");

        VBox card = new VBox(16, checkLbl, titleLbl, detailLbl, hintLbl, doneBtn);
        card.getStyleClass().add("confirm-card");
        card.setAlignment(Pos.CENTER);

        StackPane overlay = new StackPane(card);
        overlay.getStyleClass().add("confirm-overlay");
        overlay.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        overlay.setOpacity(0);
        doneBtn.setOnAction(e -> dismissOverlay(overlay));
        overlay.setOnMouseClicked(e -> { if (e.getTarget() == overlay) dismissOverlay(overlay); });
        stackRoot.getChildren().add(overlay);

        FadeTransition fadeIn = new FadeTransition(Duration.millis(220), overlay);
        fadeIn.setToValue(1);
        fadeIn.play();

        PauseTransition autoDismiss = new PauseTransition(Duration.seconds(8));
        autoDismiss.setOnFinished(e -> dismissOverlay(overlay));
        autoDismiss.play();
    }

    private void dismissOverlay(StackPane overlay) {
        if (!stackRoot.getChildren().contains(overlay)) return;
        FadeTransition out = new FadeTransition(Duration.millis(180), overlay);
        out.setToValue(0);
        out.setOnFinished(e -> stackRoot.getChildren().remove(overlay));
        out.play();
    }

    private void showToast(String message) {
        Label toast = new Label(message);
        toast.getStyleClass().add("toast");
        toast.setOpacity(0);
        StackPane.setAlignment(toast, Pos.BOTTOM_CENTER);
        StackPane.setMargin(toast, new Insets(0, 0, 88, 0));
        stackRoot.getChildren().add(toast);

        FadeTransition fi   = new FadeTransition(Duration.millis(160), toast); fi.setToValue(1);
        PauseTransition hold = new PauseTransition(Duration.millis(1600));
        FadeTransition fo   = new FadeTransition(Duration.millis(220), toast); fo.setToValue(0);
        fo.setOnFinished(e -> stackRoot.getChildren().remove(toast));
        new SequentialTransition(fi, hold, fo).play();
    }

    static class CartItem {
        final MenuItem menuItem;
        int quantity;
        String notes = "";
        CartItem(MenuItem item) { this.menuItem = item; this.quantity = 1; }
        double subtotal() { return menuItem.getPrice() * quantity; }
    }
}

