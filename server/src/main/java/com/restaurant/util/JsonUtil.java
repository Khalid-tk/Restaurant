package com.restaurant.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

/**
 * Shared Gson instance for protocol serialization.
 */
public final class JsonUtil {

    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    private JsonUtil() {}

    public static Gson gson() {
        return GSON;
    }
}
