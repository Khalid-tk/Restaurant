package com.restaurant.customer;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.ArcType;
import javafx.scene.SnapshotParameters;

import java.util.HashMap;
import java.util.Map;

public final class ImageGenerator {

    private static final int W = 280;
    private static final int H = 180;
    private static final Map<String, Image> CACHE = new HashMap<>();

    private ImageGenerator() {}

    
    public static Image forItem(String itemId, String category, String name) {
        return CACHE.computeIfAbsent(itemId, k -> generate(category, name.toLowerCase()));
    }

    private static Image generate(String category, String name) {
        Canvas canvas = new Canvas(W, H);
        GraphicsContext g = canvas.getGraphicsContext2D();

        drawBackground(g, category);

        if (name.contains("burger") || name.contains("cheeseburger")) drawBurger(g);
        else if (name.contains("pizza")) drawPizza(g, name.contains("pepperoni"));
        else if (name.contains("salad")) drawSalad(g);
        else if (name.contains("soup")) drawSoup(g);
        else if (name.contains("cake") || name.contains("lava")) drawCake(g);
        else if (name.contains("ice cream") || name.contains("ice-cream")) drawIceCream(g);
        else if (name.contains("cola") || name.contains("juice") || name.contains("drink")) drawDrink(g, name);
        else if ("Mains".equals(category))    drawGenericMain(g);
        else if ("Starters".equals(category)) drawGenericStarter(g);
        else if ("Desserts".equals(category)) drawGenericDessert(g);
        else if ("Drinks".equals(category))   drawDrink(g, name);
        else drawGenericMain(g);

        drawVignette(g);

        SnapshotParameters sp = new SnapshotParameters();
        sp.setFill(Color.TRANSPARENT);
        WritableImage img = new WritableImage(W, H);
        canvas.snapshot(sp, img);
        return img;
    }

    private static void drawBackground(GraphicsContext g, String category) {
        String[] stops = switch (category) {
            case "Mains"    -> new String[]{"#FFF8E1", "#FFECB3"};
            case "Starters" -> new String[]{"#F1F8E9", "#DCEDC8"};
            case "Desserts" -> new String[]{"#FCE4EC", "#F8BBD0"};
            case "Drinks"   -> new String[]{"#E3F2FD", "#BBDEFB"};
            default         -> new String[]{"#F5F5F5", "#E0E0E0"};
        };
        LinearGradient bg = new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
            new Stop(0, Color.web(stops[0])), new Stop(1, Color.web(stops[1])));
        g.setFill(bg);
        g.fillRect(0, 0, W, H);
    }

    private static void drawVignette(GraphicsContext g) {
        RadialGradient v = new RadialGradient(0, 0, 0.5, 0.5, 0.7, true, CycleMethod.NO_CYCLE,
            new Stop(0, Color.TRANSPARENT),
            new Stop(1, Color.rgb(0, 0, 0, 0.12)));
        g.setFill(v);
        g.fillRect(0, 0, W, H);
    }

    private static void drawPlate(GraphicsContext g, double cx, double cy) {
        g.setFill(Color.rgb(255, 255, 255, 0.55));
        g.fillOval(cx - 82, cy - 28, 164, 58);
        g.setFill(Color.rgb(240, 240, 240, 0.6));
        g.fillOval(cx - 72, cy - 22, 144, 46);
    }

    private static void drawBurger(GraphicsContext g) {
        double cx = W * 0.5, cy = H * 0.58;
        drawPlate(g, cx, cy + 28);

        g.setFill(Color.web("#D4A373"));
        g.fillRoundRect(cx - 58, cy + 18, 116, 22, 22, 22);

        g.setFill(Color.web("#5D4037"));
        g.fillRoundRect(cx - 54, cy + 3, 108, 18, 14, 14);

        double[] cx1 = {cx - 54, cx + 54, cx + 64, cx - 64};
        double[] cy1 = {cy + 3,  cy + 3,  cy + 12, cy + 12};
        g.setFill(Color.web("#FDD835"));
        g.fillPolygon(cx1, cy1, 4);

        g.setFill(Color.web("#558B2F"));
        g.fillRoundRect(cx - 58, cy - 6, 116, 14, 14, 14);

        g.setFill(Color.web("#F5A623"));
        g.fillArc(cx - 54, cy - 50, 108, 62, 0, 180, ArcType.ROUND);

        g.setFill(Color.web("#F0E68C"));
        for (int i = 0; i < 5; i++) {
            double sx = cx - 28 + i * 14;
            double sy = cy - 34 + (i % 2 == 0 ? 0 : 6);
            g.fillOval(sx - 3, sy - 2, 7, 4);
        }
    }

    private static void drawPizza(GraphicsContext g, boolean pepperoni) {
        double cx = W * 0.5, cy = H * 0.55;
        double r = 62;

        g.setFill(Color.web("#F57F17"));
        g.fillOval(cx - r, cy - r * 0.72, r * 2, r * 1.44);

        g.setStroke(Color.web("#A1560B"));
        g.setLineWidth(7);
        g.strokeOval(cx - r, cy - r * 0.72, r * 2, r * 1.44);

        g.setFill(Color.web("#E53935"));
        g.fillOval(cx - r * 0.88, cy - r * 0.64, r * 1.76, r * 1.28);

        g.setFill(Color.web("#FFFDE7"));
        double[][] moz = {{cx - 22, cy - 8}, {cx + 18, cy - 4}, {cx - 5, cy + 18}, {cx + 5, cy - 26}};
        for (double[] m : moz) g.fillOval(m[0] - 9, m[1] - 7, 18, 13);

        if (pepperoni) {
            g.setFill(Color.web("#8D1C09"));
            double[][] tops = {{cx - 24, cy - 14}, {cx + 22, cy + 2}, {cx - 2, cy + 22}, {cx + 6, cy - 28}};
            for (double[] t : tops) g.fillOval(t[0] - 9, t[1] - 7, 18, 12);
        }
    }

    private static void drawSalad(GraphicsContext g) {
        double cx = W * 0.5, cy = H * 0.62;
        drawPlate(g, cx, cy + 12);

        Color[] greens = {Color.web("#4CAF50"), Color.web("#388E3C"),
                          Color.web("#66BB6A"), Color.web("#2E7D32"), Color.web("#81C784")};
        double[][] pos = {{cx - 32, cy - 18}, {cx + 18, cy - 22}, {cx - 12, cy - 12},
                          {cx + 28, cy - 14}, {cx - 2,  cy - 4 }, {cx + 8,  cy - 26}};
        for (int i = 0; i < pos.length; i++) {
            g.setFill(greens[i % greens.length]);
            g.fillOval(pos[i][0] - 18, pos[i][1] - 14, 36, 26);
        }
        g.setFill(Color.web("#F9A825"));
        g.fillRoundRect(cx - 16, cy - 12, 12, 12, 3, 3);
        g.fillRoundRect(cx + 6, cy - 8, 10, 10, 3, 3);
        g.setFill(Color.web("#FFF9C4"));
        g.fillRoundRect(cx - 4, cy - 22, 16, 5, 3, 3);
    }

    private static void drawSoup(GraphicsContext g) {
        double cx = W * 0.5, cy = H * 0.60;

        g.setFill(Color.web("#FAFAFA"));
        g.fillOval(cx - 68, cy - 16, 136, 70);
        g.setFill(Color.web("#E65100"));
        g.fillOval(cx - 58, cy - 8, 116, 52);
        RadialGradient hl = new RadialGradient(0, 0, 0.4, 0.3, 0.5, true, CycleMethod.NO_CYCLE,
            new Stop(0, Color.rgb(255, 200, 100, 0.4)), new Stop(1, Color.TRANSPARENT));
        g.setFill(hl);
        g.fillOval(cx - 58, cy - 8, 116, 52);
        g.setFill(Color.web("#F9A825"));
        g.fillRoundRect(cx - 10, cy + 10, 20, 14, 4, 4);
        g.setStroke(Color.rgb(255, 255, 255, 0.5));
        g.setLineWidth(2.5);
        for (int i = 0; i < 3; i++) {
            double sx = cx - 20 + i * 20;
            g.beginPath();
            g.moveTo(sx, cy - 14);
            g.bezierCurveTo(sx - 6, cy - 22, sx + 6, cy - 30, sx, cy - 38);
            g.stroke();
        }
    }

    private static void drawCake(GraphicsContext g) {
        double cx = W * 0.5, cy = H * 0.55;

        double[] sx = {cx, cx - 56, cx + 56};
        double[] sy = {cy - 54, cy + 10, cy + 10};
        g.setFill(Color.web("#6D4C41"));
        g.fillPolygon(sx, sy, 3);

        g.setFill(Color.web("#5D4037"));
        g.fillRect(cx - 56, cy + 10, 112, 20);

        g.setFill(Color.web("#FAFAFA"));
        g.fillRect(cx - 56, cy + 6,  112, 5);
        g.fillRect(cx - 40, cy - 22, 80, 5);

        double[] fx = {cx, cx - 56, cx + 56};
        double[] fy = {cy - 62, cy + 3, cy + 3};
        g.setFill(Color.web("#FFF9C4"));
        g.fillPolygon(fx, fy, 3);

        g.setFill(Color.web("#3E2723"));
        for (int i = -2; i <= 2; i++) {
            double dx = cx + i * 20;
            g.fillRoundRect(dx - 4, cy - 60, 8, 14 + Math.abs(i) * 4, 4, 4);
        }

        g.setFill(Color.web("#E53935"));
        g.fillOval(cx - 10, cy - 82, 20, 20);
        g.setStroke(Color.web("#1B5E20"));
        g.setLineWidth(2);
        g.strokeLine(cx, cy - 82, cx + 6, cy - 92);
    }

    private static void drawIceCream(GraphicsContext g) {
        double cx = W * 0.5, cy = H * 0.55;

        double[] conex = {cx - 24, cx + 24, cx};
        double[] coney = {cy + 12, cy + 12, cy + 66};
        g.setFill(Color.web("#FFCA28"));
        g.fillPolygon(conex, coney, 3);
        g.setStroke(Color.web("#FF8F00"));
        g.setLineWidth(1.5);
        for (int i = -2; i <= 2; i++)
            g.strokeLine(cx + i * 10, cy + 12, cx + i * 3, cy + 66);

        g.setFill(Color.web("#EF9A9A"));
        g.fillOval(cx - 30, cy - 28, 60, 50);
        g.setFill(Color.web("#FFF8E1"));
        g.fillOval(cx - 24, cy - 54, 48, 46);

        RadialGradient hl = new RadialGradient(0, 0, 0.35, 0.28, 0.5, true, CycleMethod.NO_CYCLE,
            new Stop(0, Color.rgb(255, 255, 255, 0.55)), new Stop(1, Color.TRANSPARENT));
        g.setFill(hl);
        g.fillOval(cx - 24, cy - 54, 48, 46);

        Color[] cols = {Color.RED, Color.web("#1565C0"), Color.web("#2E7D32"), Color.web("#F9A825")};
        double[][] spk = {{cx - 12, cy - 50}, {cx + 6, cy - 44}, {cx - 4, cy - 36},
                          {cx + 14, cy - 56}, {cx - 18, cy - 40}, {cx + 2, cy - 62}};
        for (int i = 0; i < spk.length; i++) {
            g.setFill(cols[i % cols.length]);
            g.fillRoundRect(spk[i][0], spk[i][1], 9, 3, 2, 2);
        }
    }

    private static void drawDrink(GraphicsContext g, String name) {
        double cx = W * 0.5;
        double top = H * 0.14;
        double gh = H * 0.64;
        double gw = 52;

        boolean isDark = name.contains("cola") || name.contains("coffee");
        boolean isOrange = name.contains("juice") || name.contains("orange");
        Color liquid = isDark ? Color.web("#3E2723") : isOrange ? Color.web("#EF6C00") : Color.web("#42A5F5");

        double[] gx = {cx - gw * 0.65, cx + gw * 0.65, cx + gw * 0.5, cx - gw * 0.5};
        double[] gy = {top + gh, top + gh, top, top};

        g.setFill(liquid.deriveColor(0, 1, 1, 0.85));
        g.fillPolygon(gx, gy, 4);

        g.setStroke(Color.rgb(255, 255, 255, 0.65));
        g.setLineWidth(3);
        g.strokePolygon(gx, gy, 4);

        g.setFill(Color.rgb(255, 255, 255, 0.35));
        g.fillRoundRect(cx - 20, top + gh * 0.28, 18, 18, 4, 4);
        g.fillRoundRect(cx + 5,  top + gh * 0.38, 16, 16, 4, 4);

        g.setFill(Color.rgb(255, 255, 255, 0.42));
        double[][] bubs = {{cx - 8, top + gh * 0.52}, {cx + 6, top + gh * 0.62},
                           {cx - 2, top + gh * 0.72}, {cx + 16, top + gh * 0.55}};
        for (double[] b : bubs) g.fillOval(b[0] - 4, b[1] - 4, 8, 8);

        g.setFill(Color.web("#EF5350"));
        g.fillRect(cx + 22, top - 18, 5, gh * 0.68);

        LinearGradient glassHL = new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
            new Stop(0, Color.rgb(255, 255, 255, 0.22)),
            new Stop(0.3, Color.TRANSPARENT));
        g.setFill(glassHL);
        g.fillPolygon(gx, gy, 4);
    }

    private static void drawGenericMain(GraphicsContext g) {
        double cx = W * 0.5, cy = H * 0.58;
        drawPlate(g, cx, cy + 20);
        g.setFill(Color.web("#6D4C41"));
        g.fillRoundRect(cx - 50, cy - 20, 100, 60, 30, 30);
        g.setFill(Color.web("#FF7043"));
        g.fillRoundRect(cx - 42, cy - 12, 84, 44, 24, 24);
        g.setFill(Color.web("#4CAF50"));
        g.fillOval(cx - 10, cy - 28, 20, 12);
    }

    private static void drawGenericStarter(GraphicsContext g) {
        drawSalad(g);
    }

    private static void drawGenericDessert(GraphicsContext g) {
        drawCake(g);
    }
}
