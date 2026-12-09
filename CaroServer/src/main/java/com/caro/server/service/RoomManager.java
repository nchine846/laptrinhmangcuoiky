package com.caro.server.service;

import com.caro.server.dao.MatchDAO;
import com.caro.server.dao.UserDAO;
import com.caro.server.model.RoomInfo;
import com.caro.server.network.ClientHandler;
import com.caro.server.protocol.MessageType;
import com.caro.server.protocol.Packet;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Tầng Service - Quản lý toàn bộ phòng chơi trên Server.
 * Dùng ConcurrentHashMap kết hợp đồng bộ hóa (synchronized) để chống Race Condition
 * khi nhiều người chơi cùng tạo phòng hoặc cùng bấm vào 1 phòng tại cùng một thời điểm.
 */
public class RoomManager {
    private final ConcurrentHashMap<String, GameRoom> rooms = new ConcurrentHashMap<>();
    private final AtomicInteger roomSeq = new AtomicInteger(1000);
    private final ScheduledExecutorService turnTimerScheduler = Executors.newScheduledThreadPool(4);

    private final int boardSize;
    private final int turnSeconds;
    private final UserDAO userDAO;
    private final MatchDAO matchDAO;
    private final AuthService authService;

    public RoomManager(int boardSize, int turnSeconds, UserDAO userDAO, MatchDAO matchDAO, AuthService authService) {
        this.boardSize = boardSize;
        this.turnSeconds = turnSeconds;
        this.userDAO = userDAO;
        this.matchDAO = matchDAO;
        this.authService = authService;
    }

    public synchronized GameRoom createRoom(ClientHandler host, String roomName) {
        if (host.getCurrentRoom() != null) {
            host.sendPacket(Packet.error("Bạn đang ở trong một phòng khác."));
            return null;
        }
        String id = "R" + roomSeq.incrementAndGet();
        String safeName = (roomName == null || roomName.trim().isEmpty())
                ? "Phòng của " + host.getCurrentUser().getUsername()
                : roomName.trim();
        if (safeName.length() > 40) {
            safeName = safeName.substring(0, 40);
        }

        GameRoom room = new GameRoom(id, safeName, host, boardSize, turnSeconds, userDAO, matchDAO, turnTimerScheduler);
        rooms.put(id, room);
        host.setCurrentRoom(room);

        host.sendPacket(new Packet(MessageType.ROOM_CREATED)
                .put("roomId", id)
                .put("roomName", safeName));
        broadcastRoomListToLobby();
        return room;
    }

    /**
     * Đồng bộ hóa khi nhiều Client cùng yêu cầu vào 1 phòng.
     * Chỉ 1 người vào được, người còn lại nhận thông báo phòng đã đầy.
     */
    public synchronized void joinRoom(ClientHandler guest, String roomId) {
        if (guest.getCurrentRoom() != null) {
            guest.sendPacket(Packet.error("Bạn đang ở trong một phòng khác."));
            return;
        }
        if (roomId == null || roomId.trim().isEmpty()) {
            guest.sendPacket(Packet.error("Mã phòng không hợp lệ."));
            return;
        }
        GameRoom room = rooms.get(roomId.trim());
        if (room == null) {
            guest.sendPacket(Packet.error("Phòng không tồn tại hoặc đã bị hủy."));
            return;
        }
        if (!room.join(guest)) {
            guest.sendPacket(Packet.error("Phòng đã đầy hoặc đang trong trận đấu."));
            return;
        }

        guest.sendPacket(new Packet(MessageType.ROOM_JOINED)
                .put("roomId", room.getRoomId())
                .put("roomName", room.getRoomName()));

        room.startMatch();
        broadcastRoomListToLobby();
    }

    /**
     * Ghép trận nhanh (Quick Match): tự động vào phòng đang chờ đầu tiên, nếu không có thì tạo phòng mới.
     */
    public synchronized void quickMatch(ClientHandler player) {
        if (player.getCurrentRoom() != null) {
            player.sendPacket(Packet.error("Bạn đang ở trong một phòng khác."));
            return;
        }
        for (GameRoom room : rooms.values()) {
            if (room.isJoinable()) {
                joinRoom(player, room.getRoomId());
                return;
            }
        }
        createRoom(player, "Ghép nhanh - " + player.getCurrentUser().getUsername());
    }

    public synchronized void leaveRoom(ClientHandler player, boolean disconnected) {
        GameRoom room = player.getCurrentRoom();
        if (room == null) {
            return;
        }
        boolean empty = room.handlePlayerExit(player, disconnected);
        if (empty) {
            rooms.remove(room.getRoomId());
            System.out.println("[RoomManager] Đã tự động hủy phòng trống: " + room.getRoomId());
        }
        if (!disconnected) {
            player.sendPacket(new Packet(MessageType.ROOM_LEFT).put("roomId", room.getRoomId()));
        }
        broadcastRoomListToLobby();
    }

    public List<RoomInfo> getRoomList() {
        List<RoomInfo> list = new ArrayList<>();
        for (GameRoom room : rooms.values()) {
            if (!room.isEmpty()) {
                list.add(room.toRoomInfo());
            }
        }
        return list;
    }

    public Packet buildRoomListPacket() {
        Packet packet = new Packet(MessageType.ROOM_LIST);
        JsonElement roomsJson = Packet.gson().toJsonTree(getRoomList());
        packet.getPayload().add("rooms", roomsJson);
        packet.put("onlineCount", authService.getOnlineCount());
        return packet;
    }

    public void broadcastRoomListToLobby() {
        Packet packet = buildRoomListPacket();
        for (ClientHandler client : authService.getOnlineClients()) {
            if (client.getCurrentRoom() == null) {
                client.sendPacket(packet);
            }
        }
    }

    public void shutdown() {
        turnTimerScheduler.shutdownNow();
    }
}
