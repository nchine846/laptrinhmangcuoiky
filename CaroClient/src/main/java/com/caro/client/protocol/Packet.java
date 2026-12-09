package com.caro.client.protocol;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;

/**
 * Gói tin JSON chuẩn giao tiếp giữa Client và Server.
 */
public class Packet {
    private static final Gson GSON = new Gson();

    private String type;
    private JsonObject payload;

    public Packet() {
        this.payload = new JsonObject();
    }

    public Packet(String type) {
        this.type = type;
        this.payload = new JsonObject();
    }

    public String getType() {
        return type;
    }

    public JsonObject getPayload() {
        if (payload == null) {
            payload = new JsonObject();
        }
        return payload;
    }

    public Packet put(String key, String value) {
        getPayload().addProperty(key, value);
        return this;
    }

    public Packet put(String key, Number value) {
        getPayload().addProperty(key, value);
        return this;
    }

    public Packet put(String key, Boolean value) {
        getPayload().addProperty(key, value);
        return this;
    }

    public String getString(String key, String defaultValue) {
        if (payload != null && payload.has(key) && !payload.get(key).isJsonNull()) {
            return payload.get(key).getAsString();
        }
        return defaultValue;
    }

    public int getInt(String key, int defaultValue) {
        if (payload != null && payload.has(key) && !payload.get(key).isJsonNull()) {
            try {
                return payload.get(key).getAsInt();
            } catch (Exception ignored) {
            }
        }
        return defaultValue;
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        if (payload != null && payload.has(key) && !payload.get(key).isJsonNull()) {
            try {
                return payload.get(key).getAsBoolean();
            } catch (Exception ignored) {
            }
        }
        return defaultValue;
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    public static Packet fromJson(String json) throws JsonSyntaxException {
        return GSON.fromJson(json, Packet.class);
    }
}
