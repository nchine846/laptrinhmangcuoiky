package com.caro.server.protocol;

/**
 * Định nghĩa toàn bộ các loại gói tin trong giao thức ứng dụng (Application-Layer Protocol).
 * Truyền tải dưới dạng NDJSON (mỗi dòng 1 chuỗi JSON) qua TCP Socket.
 */
public final class MessageType {
    private MessageType() {}

    // ===== Client -> Server =====
    public static final String REGISTER = "REGISTER";
    public static final String LOGIN = "LOGIN";
    public static final String LOGOUT = "LOGOUT";
    public static final String LIST_ROOMS = "LIST_ROOMS";
    public static final String CREATE_ROOM = "CREATE_ROOM";
    public static final String JOIN_ROOM = "JOIN_ROOM";
    public static final String SPECTATE_ROOM = "SPECTATE_ROOM";
    public static final String QUICK_MATCH = "QUICK_MATCH";
    public static final String LEAVE_ROOM = "LEAVE_ROOM";
    public static final String MOVE = "MOVE";
    public static final String HINT_REQUEST = "HINT_REQUEST";
    public static final String CHAT = "CHAT";
    public static final String SURRENDER = "SURRENDER";
    public static final String REMATCH_REQUEST = "REMATCH_REQUEST";
    public static final String REMATCH_RESPONSE = "REMATCH_RESPONSE";
    public static final String LEADERBOARD = "LEADERBOARD";
    public static final String MATCH_HISTORY = "MATCH_HISTORY";
    public static final String PROFILE = "PROFILE";
    public static final String PING = "PING";

    // ===== Server -> Client =====
    public static final String REGISTER_OK = "REGISTER_OK";
    public static final String LOGIN_OK = "LOGIN_OK";
    public static final String PROFILE_DATA = "PROFILE_DATA";
    public static final String ROOM_LIST = "ROOM_LIST";
    public static final String ROOM_CREATED = "ROOM_CREATED";
    public static final String ROOM_JOINED = "ROOM_JOINED";
    public static final String ROOM_LEFT = "ROOM_LEFT";
    public static final String GAME_START = "GAME_START";
    public static final String SPECTATE_START = "SPECTATE_START";
    public static final String MOVE_ACK = "MOVE_ACK";
    public static final String OPPONENT_MOVE = "OPPONENT_MOVE";
    public static final String HINT_RESPONSE = "HINT_RESPONSE";
    public static final String TURN_TIMER = "TURN_TIMER";
    public static final String CHAT_MESSAGE = "CHAT_MESSAGE";
    public static final String GAME_OVER = "GAME_OVER";
    public static final String REMATCH_OFFER = "REMATCH_OFFER";
    public static final String REMATCH_DECLINED = "REMATCH_DECLINED";
    public static final String LEADERBOARD_DATA = "LEADERBOARD_DATA";
    public static final String HISTORY_DATA = "HISTORY_DATA";
    public static final String ERROR = "ERROR";
    public static final String PONG = "PONG";
}
