package com.restaurant.client;

import javafx.application.Application;
import javafx.stage.Stage;

public class CustomerApp extends Application {

    @Override
    public void start(Stage stage) {
        new CustomerController().start(stage);
    }

    public static void main(String[] args) {
        launch(args);
    }
}
