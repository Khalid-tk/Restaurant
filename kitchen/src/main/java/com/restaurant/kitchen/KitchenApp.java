package com.restaurant.kitchen;

import javafx.application.Application;
import javafx.stage.Stage;

public class KitchenApp extends Application {

    @Override
    public void start(Stage stage) {
        new KitchenController().start(stage);
    }

    public static void main(String[] args) {
        launch(args);
    }
}
