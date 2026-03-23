package com.restaurant.server.protocol;

public class Response {

    private final boolean success;
    private final String  type;
    private final Object  data;
    private final String  error;
    private final String  requestId;
    private final long    timestamp;

    private Response(boolean success, String type, Object data, String error, String requestId) {
        this.success   = success;
        this.type      = type;
        this.data      = data;
        this.error     = error;
        this.requestId = requestId;
        this.timestamp = System.currentTimeMillis();
    }

    public static Response ok(String type, Object data, String requestId) {
        return new Response(true, type, data, null, requestId);
    }

    public static Response ok(String type, Object data) {
        return new Response(true, type, data, null, null);
    }

    public static Response error(String type, String message, String requestId) {
        return new Response(false, type, null, message, requestId);
    }

    public static Response error(String type, String message) {
        return new Response(false, type, null, message, null);
    }

    public boolean isSuccess()    { return success; }
    public String  getType()      { return type; }
    public Object  getData()      { return data; }
    public String  getError()     { return error; }
    public String  getRequestId() { return requestId; }
    public long    getTimestamp() { return timestamp; }
}
