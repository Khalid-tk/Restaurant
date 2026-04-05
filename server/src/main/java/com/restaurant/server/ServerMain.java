package com.restaurant.server;

import com.restaurant.server.net.RestaurantServer;

/** Prefer {@link RestaurantServer#main(String[])} as the application entry point. */
@Deprecated
public class ServerMain {

    public static void main(String[] args) {
        RestaurantServer.main(args);
    }
}
