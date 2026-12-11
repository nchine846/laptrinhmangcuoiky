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
 * Hỗ trợ: tạo phòng tùy chỉnh (kích thước bàn cờ, thời gian lượt, mật khẩu),
 * vào phòng, theo dõi trận đấu (Spectator), ghép trận nhanh và tự động hủy phòng trống.
 */
public class RoomManager {
    private final ConcurrentHashMap<String, GameRoom> rooms = new ConcurrentHashMap<>();
    private final AtomicInteger roomSeq = new AtomicInteger(1000);
    private final ScheduledExecutorService turnTimerScheduler = Executors.newScheduledThreadPool(4);

    private final int defaultBoardSize;
    private final int defaultTurnSeconds;
    private final UserDAO userDAO;
    private final MatchDAO matchDAO;
    private final AuthService authService;

    public RoomManager(int defaultBoardSize, int defaultTurnSeconds, UserDAO userDAO, MatchDAO matchDAO, AuthService authService) {
        this.defaultBoardSize = defaultBoardSize;
        this.defaultTurnSeconds = defaultTurnSeconds;
        this.userDAO = userDAO;
        this.matchDAO = matchDAO;
        this.authService = authService;
    }

    public synchronized GameRoom createRoom(ClientHandler host, String roomName, int boardSize, int turnSeconds,
                                            String gameRuleStr, int eloBet, String password) {
        if (host.getCurrentRoom() != null) {
            host.sendPacket(Packet.error("Bạn đang ở trong một phòng khác."));
            return null;
        }
        int validEloBet = Math.max(0, Math.min(500, eloBet));
        if (validEloBet > 0 && host.getCurrentUser().getElo() < validEloBet) {
            host.sendPacket(Packet.error("Bạn không đủ điểm Elo để tạo phòng cược " + validEloBet
                    + " Elo (Elo hiện tại: " + host.getCurrentUser().getElo() + ")."));
            return null;
        }

        String id = "R" + roomSeq.incrementAndGet();
        String safeName = (roomName == null || roomName.trim().isEmpty())
                ? "Phòng của " + host.getCurrentUser().getUsername()
                : roomName.trim();
        if (safeName.length() > 40) {
            safeName = safeName.substring(0, 40);
        }

        // Validate kích thước bàn cờ (15 hoặc 20, mặc định defaultBoardSize)
        int validBoardSize = (boardSize == 15 || boardSize == 20) ? boardSize : defaultBoardSize;
        // Validate thời gian mỗi lượt (10..120 giây, mặc định defaultTurnSeconds)
        int validTurnSeconds = (turnSeconds >= 10 && turnSeconds <= 120) ? turnSeconds : defaultTurnSeconds;
        GameEngine.GameRule rule = GameEngine.GameRule.fromString(gameRuleStr);
        String safePassword = (password != null) ? password.trim() : "";
        if (safePassword.length() > 30) {
            safePassword = safePassword.substring(0, 30);
        }

        GameRoom room = new GameRoom(id, safeName, host, validBoardSize, validTurnSeconds, rule, validEloBet,
                safePassword, userDAO, matchDAO, turnTimerScheduler);
        rooms.put(id, room);
        host.setCurrentRoom(room);

        host.sendPacket(new Packet(MessageType.ROOM_CREATED)
                .put("roomId", id)
                .put("roomName", safeName)
                .put("boardSize", validBoardSize)
                .put("turnSeconds", validTurnSeconds)
                .put("gameRule", rule.name())
                .put("eloBet", validEloBet)
                .put("hasPassword", room.hasPassword()));
        broadcastRoomListToLobby();
        return room;
    }

    /**
     * Đồng bộ hóa khi nhiều Client cùng yêu cầu vào 1 phòng.
     * Kiểm tra mật khẩu nếu là phòng riêng tư và kiểm tra đủ Elo nếu phòng có mức cược.
     */
    public synchronized void joinRoom(ClientHandler guest, String roomId, String password) {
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
        if (!room.checkPassword(password)) {
            guest.sendPacket(Packet.error("Mật khẩu phòng không chính xác."));
            return;
        }
        if (room.getEloBet() > 0 && guest.getCurrentUser().getElo() < room.getEloBet()) {
            guest.sendPacket(Packet.error("Bạn không đủ điểm Elo để vào phòng cược " + room.getEloBet()
                    + " Elo (Elo hiện tại: " + guest.getCurrentUser().getElo() + ")."));
            return;
        }
        if (!room.join(guest)) {
            guest.sendPacket(Packet.error("Phòng đã đầy hoặc đang trong trận đấu. Bạn có thể bấm 'Xem trận đấu' để theo dõi!"));
            return;
        }

        guest.sendPacket(new Packet(MessageType.ROOM_JOINED)
                .put("roomId", room.getRoomId())
                .put("roomName", room.getRoomName()));

        room.startMatch();
        broadcastRoomListToLobby();
    }

    /**
     * Vào theo dõi trực tiếp trận đấu (Spectator Mode).
     */
    public synchronized void spectateRoom(ClientHandler spectator, String roomId, String password) {
        if (spectator.getCurrentRoom() != null) {
            spectator.sendPacket(Packet.error("Bạn đang ở trong một phòng khác."));
            return;
        }
        if (roomId == null || roomId.trim().isEmpty()) {
            spectator.sendPacket(Packet.error("Mã phòng không hợp lệ."));
            return;
        }
        GameRoom room = rooms.get(roomId.trim());
        if (room == null || room.isEmpty()) {
            spectator.sendPacket(Packet.error("Phòng không tồn tại hoặc đã bị hủy."));
            return;
        }
        if (!room.checkPassword(password)) {
            spectator.sendPacket(Packet.error("Mật khẩu phòng không chính xác."));
            return;
        }
        if (!room.addSpectator(spectator)) {
            spectator.sendPacket(Packet.error("Không thể theo dõi phòng này."));
            return;
        }
        broadcastRoomListToLobby();
    }

    /**
     * Ghép trận nhanh (Quick Match): chỉ tự động vào phòng công khai (không mật khẩu) đang chờ.
     */
    public synchronized void quickMatch(ClientHandler player) {
        if (player.getCurrentRoom() != null) {
            player.sendPacket(Packet.error("Bạn đang ở trong một phòng khác."));
            return;
        }
        for (GameRoom room : rooms.values()) {
            if (room.isJoinable() && !room.hasPassword() && room.getEloBet() == 0) {
                joinRoom(player, room.getRoomId(), "");
                return;
            }
        }
        createRoom(player, "Ghép nhanh - " + player.getCurrentUser().getUsername(),
                defaultBoardSize, defaultTurnSeconds, "FREE_STYLE", 0, "");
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
