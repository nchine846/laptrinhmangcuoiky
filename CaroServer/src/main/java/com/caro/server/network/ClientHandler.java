package com.caro.server.network;

import com.caro.server.dao.MatchDAO;
import com.caro.server.dao.UserDAO;
import com.caro.server.model.MatchRecord;
import com.caro.server.model.User;
import com.caro.server.protocol.MessageType;
import com.caro.server.protocol.Packet;
import com.caro.server.service.AuthService;
import com.caro.server.service.GameRoom;
import com.caro.server.service.RoomManager;
import com.google.gson.JsonSyntaxException;

import java.io.BufferedReader;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;

/**
 * Tầng Network / Handler - Xử lý kết nối TCP riêng cho từng Client trên luồng của ThreadPool.
 */
public class ClientHandler implements Runnable {
    private final Socket socket;
    private final AuthService authService;
    private final RoomManager roomManager;
    private final UserDAO userDAO;
    private final MatchDAO matchDAO;

    private BufferedReader reader;
    private PrintWriter writer;
    private final Object sendLock = new Object();

    private volatile User currentUser;
    private volatile GameRoom currentRoom;
    private volatile boolean running = true;

    public ClientHandler(Socket socket, AuthService authService, RoomManager roomManager,
                         UserDAO userDAO, MatchDAO matchDAO) {
        this.socket = socket;
        this.authService = authService;
        this.roomManager = roomManager;
        this.userDAO = userDAO;
        this.matchDAO = matchDAO;
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public GameRoom getCurrentRoom() {
        return currentRoom;
    }

    public void setCurrentRoom(GameRoom currentRoom) {
        this.currentRoom = currentRoom;
    }

    @Override
    public void run() {
        String remoteAddr = socket.getRemoteSocketAddress().toString();
        System.out.println("[Network] Client kết nối từ " + remoteAddr);
        try {
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            writer = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);

            String line;
            while (running && (line = reader.readLine()) != null) {
                if (line.trim().isEmpty()) {
                    continue;
                }
                handleRawLine(line);
            }
        } catch (EOFException | SocketException e) {
            System.out.println("[Network] Client ngắt kết nối đột ngột (" + remoteAddr + "): " + e.getMessage());
        } catch (IOException e) {
            System.err.println("[Network] Lỗi I/O với Client (" + remoteAddr + "): " + e.getMessage());
        } finally {
            cleanup();
            System.out.println("[Network] Đã đóng phiên kết nối: " + remoteAddr);
        }
    }

    private void handleRawLine(String line) {
        Packet packet;
        try {
            packet = Packet.fromJson(line);
            if (packet == null || packet.getType() == null) {
                sendPacket(Packet.error("Gói tin không hợp lệ."));
                return;
            }
        } catch (JsonSyntaxException e) {
            sendPacket(Packet.error("Định dạng JSON không hợp lệ."));
            return;
        }

        String type = packet.getType();
        if (MessageType.PING.equals(type)) {
            sendPacket(new Packet(MessageType.PONG).put("ts", System.currentTimeMillis()));
            return;
        }

        if (MessageType.REGISTER.equals(type)) {
            handleRegister(packet);
            return;
        }

        if (MessageType.LOGIN.equals(type)) {
            handleLogin(packet);
            return;
        }

        // Các lệnh bên dưới yêu cầu đã đăng nhập
        if (currentUser == null) {
            sendPacket(Packet.error("Vui lòng đăng nhập trước khi thực hiện thao tác này."));
            return;
        }

        switch (type) {
            case MessageType.LOGOUT:
                roomManager.leaveRoom(this, false);
                authService.logout(currentUser, this);
                currentUser = null;
                roomManager.broadcastRoomListToLobby();
                break;

            case MessageType.PROFILE:
                User refreshed = authService.reloadUser(currentUser.getId());
                if (refreshed != null) {
                    currentUser = refreshed;
                }
                sendPacket(buildUserPacket(MessageType.PROFILE_DATA, currentUser));
                break;

            case MessageType.LIST_ROOMS:
                sendPacket(roomManager.buildRoomListPacket());
                break;

            case MessageType.CREATE_ROOM:
                roomManager.createRoom(
                        this,
                        packet.getString("roomName", ""),
                        packet.getInt("boardSize", 15),
                        packet.getInt("turnSeconds", 30),
                        packet.getString("gameRule", "FREE_STYLE"),
                        packet.getInt("eloBet", 0),
                        packet.getString("password", "")
                );
                break;

            case MessageType.JOIN_ROOM:
                roomManager.joinRoom(
                        this,
                        packet.getString("roomId", ""),
                        packet.getString("password", "")
                );
                break;

            case MessageType.SPECTATE_ROOM:
                roomManager.spectateRoom(
                        this,
                        packet.getString("roomId", ""),
                        packet.getString("password", "")
                );
                break;

            case MessageType.QUICK_MATCH:
                roomManager.quickMatch(this);
                break;

            case MessageType.LEAVE_ROOM:
                roomManager.leaveRoom(this, false);
                break;

            case MessageType.MOVE:
                if (currentRoom == null) {
                    sendPacket(Packet.error("Bạn chưa ở trong phòng chơi nào."));
                } else {
                    int row = packet.getInt("row", -1);
                    int col = packet.getInt("col", -1);
                    currentRoom.handleMove(this, row, col);
                }
                break;

            case MessageType.HINT_REQUEST:
                if (currentRoom == null) {
                    sendPacket(Packet.error("Bạn chưa ở trong phòng chơi nào."));
                } else {
                    currentRoom.handleHintRequest(this);
                }
                break;

            case MessageType.CHAT:
                if (currentRoom != null) {
                    currentRoom.handleChat(this, packet.getString("message", ""));
                }
                break;

            case MessageType.SURRENDER:
                if (currentRoom != null) {
                    currentRoom.handleSurrender(this);
                }
                break;

            case MessageType.REMATCH_REQUEST:
                if (currentRoom != null) {
                    currentRoom.handleRematchRequest(this);
                }
                break;

            case MessageType.REMATCH_RESPONSE:
                if (currentRoom != null) {
                    currentRoom.handleRematchResponse(this, packet.getBoolean("accepted", false));
                }
                break;

            case MessageType.LEADERBOARD:
                handleLeaderboard();
                break;

            case MessageType.MATCH_HISTORY:
                handleMatchHistory();
                break;

            default:
                sendPacket(Packet.error("Lệnh không được hỗ trợ: " + type));
                break;
        }
    }

    private void handleRegister(Packet packet) {
        String username = packet.getString("username", "");
        String password = packet.getString("password", "");
        AuthService.AuthResult result = authService.register(username, password);
        if (result.isSuccess()) {
            sendPacket(new Packet(MessageType.REGISTER_OK)
                    .put("message", "Đăng ký tài khoản thành công! Bạn có thể đăng nhập ngay."));
        } else {
            sendPacket(Packet.error(result.getMessage()));
        }
    }

    private void handleLogin(Packet packet) {
        if (currentUser != null) {
            sendPacket(Packet.error("Bạn đã đăng nhập rồi."));
            return;
        }
        String username = packet.getString("username", "");
        String password = packet.getString("password", "");
        AuthService.AuthResult result = authService.login(username, password, this);
        if (result.isSuccess()) {
            this.currentUser = result.getUser();
            sendPacket(buildUserPacket(MessageType.LOGIN_OK, currentUser));
            sendPacket(roomManager.buildRoomListPacket());
            roomManager.broadcastRoomListToLobby();
            System.out.println("[Auth] Người chơi đăng nhập: " + currentUser.getUsername());
        } else {
            sendPacket(Packet.error(result.getMessage()));
        }
    }

    private void handleLeaderboard() {
        try {
            List<User> top = userDAO.getLeaderboard(20);
            Packet response = new Packet(MessageType.LEADERBOARD_DATA);
            response.getPayload().add("players", Packet.gson().toJsonTree(top));
            sendPacket(response);
        } catch (SQLException e) {
            sendPacket(Packet.error("Không thể tải bảng xếp hạng: " + e.getMessage()));
        }
    }

    private void handleMatchHistory() {
        try {
            List<MatchRecord> history = matchDAO.getRecentMatchesForUser(currentUser.getId(), 20);
            Packet response = new Packet(MessageType.HISTORY_DATA);
            response.getPayload().add("matches", Packet.gson().toJsonTree(history));
            sendPacket(response);
        } catch (SQLException e) {
            sendPacket(Packet.error("Không thể tải lịch sử đấu: " + e.getMessage()));
        }
    }

    private Packet buildUserPacket(String type, User user) {
        return new Packet(type)
                .put("id", user.getId())
                .put("username", user.getUsername())
                .put("wins", user.getWins())
                .put("losses", user.getLosses())
                .put("draws", user.getDraws())
                .put("elo", user.getElo());
    }

    public void sendPacket(Packet packet) {
        if (writer == null || socket.isClosed()) {
            return;
        }
        synchronized (sendLock) {
            writer.println(packet.toJson());
            writer.flush();
        }
    }

    private void cleanup() {
        running = false;
        if (currentRoom != null) {
            roomManager.leaveRoom(this, true);
        }
        if (currentUser != null) {
            System.out.println("[Auth] Người chơi đăng xuất / rớt mạng: " + currentUser.getUsername());
            authService.logout(currentUser, this);
            currentUser = null;
            roomManager.broadcastRoomListToLobby();
        }
        try {
            if (!socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
    }
}
