package com.caro.client.ui;

import com.caro.client.network.SocketClient;
import com.caro.client.protocol.MessageType;
import com.caro.client.protocol.Packet;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Bộ điều phối trung tâm phía Client:
 * Nhận gói tin từ SocketClient (đã chuyển về Swing EDT) và cập nhật các màn hình Login / Lobby / Game.
 */
public class ClientController {
    private final SocketClient socketClient;
    private final LoginFrame loginFrame;
    private final LobbyFrame lobbyFrame;
    private final GameFrame gameFrame;

    private String currentUsername;
    private boolean loggedIn = false;

    public ClientController() {
        this.socketClient = new SocketClient(this::handlePacket, this::handleDisconnect);
        this.loginFrame = new LoginFrame(this);
        this.lobbyFrame = new LobbyFrame(this);
        this.gameFrame = new GameFrame(this);
    }

    public void start() {
        loginFrame.setVisible(true);
    }

    public void authenticate(String host, int port, String username, String password, boolean isLogin) {
        // Kết nối Socket trên luồng nền để không làm đơ UI
        new Thread(() -> {
            try {
                if (!socketClient.isConnected()) {
                    socketClient.connect(host, port);
                }
                Packet req = new Packet(isLogin ? MessageType.LOGIN : MessageType.REGISTER)
                        .put("username", username)
                        .put("password", password);
                socketClient.sendPacket(req);
            } catch (IOException ex) {
                SwingUtilities.invokeLater(() -> {
                    loginFrame.setBusy(false);
                    loginFrame.setStatus("Không thể kết nối tới Server (" + host + ":" + port + "): " + ex.getMessage(), true);
                });
            }
        }, "Caro-Connect-Thread").start();
    }

    public void logout() {
        socketClient.sendPacket(new Packet(MessageType.LOGOUT));
        socketClient.disconnectSilently();
        loggedIn = false;
        currentUsername = null;
        gameFrame.setVisible(false);
        lobbyFrame.setVisible(false);
        loginFrame.setBusy(false);
        loginFrame.setStatus("Bạn đã đăng xuất.", false);
        loginFrame.setVisible(true);
    }

    public void requestRoomList() {
        socketClient.sendPacket(new Packet(MessageType.LIST_ROOMS));
    }

    public void requestLeaderboard() {
        socketClient.sendPacket(new Packet(MessageType.LEADERBOARD));
    }

    public void requestMatchHistory() {
        socketClient.sendPacket(new Packet(MessageType.MATCH_HISTORY));
    }

    public void requestProfile() {
        socketClient.sendPacket(new Packet(MessageType.PROFILE));
    }

    public void createRoom(String roomName, int boardSize, int turnSeconds, String gameRule, int eloBet, String password) {
        socketClient.sendPacket(new Packet(MessageType.CREATE_ROOM)
                .put("roomName", roomName)
                .put("boardSize", boardSize)
                .put("turnSeconds", turnSeconds)
                .put("gameRule", gameRule != null ? gameRule : "FREE_STYLE")
                .put("eloBet", eloBet)
                .put("password", password != null ? password : ""));
    }

    public void joinRoom(String roomId, String password) {
        socketClient.sendPacket(new Packet(MessageType.JOIN_ROOM)
                .put("roomId", roomId)
                .put("password", password != null ? password : ""));
    }

    public void spectateRoom(String roomId, String password) {
        socketClient.sendPacket(new Packet(MessageType.SPECTATE_ROOM)
                .put("roomId", roomId)
                .put("password", password != null ? password : ""));
    }

    public void requestHint() {
        socketClient.sendPacket(new Packet(MessageType.HINT_REQUEST));
    }

    public void quickMatch() {
        socketClient.sendPacket(new Packet(MessageType.QUICK_MATCH));
    }

    public void leaveRoom() {
        socketClient.sendPacket(new Packet(MessageType.LEAVE_ROOM));
    }

    public void sendMove(int row, int col) {
        socketClient.sendPacket(new Packet(MessageType.MOVE).put("row", row).put("col", col));
    }

    public void sendChat(String message) {
        socketClient.sendPacket(new Packet(MessageType.CHAT).put("message", message));
    }

    public void sendSurrender() {
        socketClient.sendPacket(new Packet(MessageType.SURRENDER));
    }

    public void sendRematchRequest() {
        socketClient.sendPacket(new Packet(MessageType.REMATCH_REQUEST));
    }

    public void sendRematchResponse(boolean accepted) {
        socketClient.sendPacket(new Packet(MessageType.REMATCH_RESPONSE).put("accepted", accepted));
    }

    private void handlePacket(Packet packet) {
        String type = packet.getType();
        if (type == null) return;

        switch (type) {
            case MessageType.REGISTER_OK:
                loginFrame.setBusy(false);
                loginFrame.setStatus(packet.getString("message", "Đăng ký thành công!"), false);
                JOptionPane.showMessageDialog(loginFrame,
                        packet.getString("message", "Đăng ký thành công!"),
                        "Đăng ký thành công", JOptionPane.INFORMATION_MESSAGE);
                break;

            case MessageType.LOGIN_OK:
                loggedIn = true;
                currentUsername = packet.getString("username", "");
                loginFrame.setBusy(false);
                loginFrame.setVisible(false);
                lobbyFrame.updateProfile(
                        currentUsername,
                        packet.getInt("elo", 1000),
                        packet.getInt("wins", 0),
                        packet.getInt("losses", 0),
                        packet.getInt("draws", 0)
                );
                lobbyFrame.setVisible(true);
                requestLeaderboard();
                requestMatchHistory();
                break;

            case MessageType.PROFILE_DATA:
                lobbyFrame.updateProfile(
                        packet.getString("username", currentUsername),
                        packet.getInt("elo", 1000),
                        packet.getInt("wins", 0),
                        packet.getInt("losses", 0),
                        packet.getInt("draws", 0)
                );
                break;

            case MessageType.ROOM_LIST:
                JsonArray rooms = packet.getPayload().getAsJsonArray("rooms");
                lobbyFrame.updateRoomList(rooms, packet.getInt("onlineCount", 1));
                break;

            case MessageType.ROOM_CREATED:
                lobbyFrame.setVisible(false);
                gameFrame.enterWaitingRoom(
                        packet.getString("roomId", ""),
                        packet.getString("roomName", ""),
                        packet.getInt("boardSize", 15),
                        packet.getInt("turnSeconds", 30),
                        packet.getString("gameRule", "FREE_STYLE"),
                        packet.getInt("eloBet", 0));
                gameFrame.setVisible(true);
                break;

            case MessageType.ROOM_JOINED:
                lobbyFrame.setVisible(false);
                gameFrame.setVisible(true);
                break;

            case MessageType.ROOM_LEFT:
                gameFrame.setVisible(false);
                lobbyFrame.setVisible(true);
                String leaveMsg = packet.getString("message", "");
                if (!leaveMsg.isEmpty()) {
                    JOptionPane.showMessageDialog(lobbyFrame, leaveMsg, "Thông báo", JOptionPane.INFORMATION_MESSAGE);
                }
                requestProfile();
                requestRoomList();
                requestLeaderboard();
                requestMatchHistory();
                break;

            case MessageType.GAME_START:
                lobbyFrame.setVisible(false);
                gameFrame.startGame(
                        packet.getString("roomId", ""),
                        packet.getString("roomName", ""),
                        packet.getInt("boardSize", 15),
                        packet.getInt("turnSeconds", 30),
                        packet.getString("gameRule", "FREE_STYLE"),
                        packet.getInt("eloBet", 0),
                        packet.getInt("maxHints", 2),
                        packet.getString("yourSymbol", "X"),
                        packet.getString("currentTurn", "X"),
                        packet.getString("playerX", "X"),
                        packet.getInt("playerXElo", 1000),
                        packet.getString("playerO", "O"),
                        packet.getInt("playerOElo", 1000)
                );
                gameFrame.setVisible(true);
                break;

            case MessageType.SPECTATE_START:
                lobbyFrame.setVisible(false);
                JsonArray moves = packet.getPayload().has("moves") && packet.getPayload().get("moves").isJsonArray()
                        ? packet.getPayload().getAsJsonArray("moves")
                        : new JsonArray();
                gameFrame.enterSpectateMode(
                        packet.getString("roomId", ""),
                        packet.getString("roomName", ""),
                        packet.getInt("boardSize", 15),
                        packet.getString("gameRule", "FREE_STYLE"),
                        packet.getInt("eloBet", 0),
                        packet.getInt("remainingSeconds", 30),
                        packet.getString("status", "PLAYING"),
                        packet.getString("currentTurn", ""),
                        packet.getString("playerX", "Đang chờ..."),
                        packet.getInt("playerXElo", 0),
                        packet.getString("playerO", "Đang chờ..."),
                        packet.getInt("playerOElo", 0),
                        moves
                );
                gameFrame.setVisible(true);
                break;

            case MessageType.HINT_RESPONSE:
                gameFrame.showHint(
                        packet.getInt("row", -1),
                        packet.getInt("col", -1),
                        packet.getInt("remainingHints", 0));
                break;

            case MessageType.MOVE_ACK:
            case MessageType.OPPONENT_MOVE:
                gameFrame.applyMove(
                        packet.getInt("row", -1),
                        packet.getInt("col", -1),
                        packet.getString("symbol", ""),
                        packet.getString("nextTurn", ""));
                break;

            case MessageType.TURN_TIMER:
                gameFrame.updateTimer(packet.getInt("remainingSeconds", 0));
                break;

            case MessageType.CHAT_MESSAGE:
                gameFrame.appendChat(
                        packet.getString("sender", ""),
                        packet.getString("message", ""));
                break;

            case MessageType.GAME_OVER:
                handleGameOver(packet);
                break;

            case MessageType.REMATCH_OFFER:
                String from = packet.getString("from", "Đối thủ");
                int choice = JOptionPane.showConfirmDialog(gameFrame,
                        from + " muốn mời bạn chơi lại ván mới. Bạn có đồng ý không?",
                        "Lời mời chơi lại",
                        JOptionPane.YES_NO_OPTION);
                sendRematchResponse(choice == JOptionPane.YES_OPTION);
                break;

            case MessageType.REMATCH_DECLINED:
                gameFrame.enableRematchButton();
                gameFrame.appendChat("Hệ thống", packet.getString("message", "Đối thủ từ chối chơi lại."));
                break;

            case MessageType.LEADERBOARD_DATA:
                lobbyFrame.updateLeaderboard(packet.getPayload().getAsJsonArray("players"));
                break;

            case MessageType.HISTORY_DATA:
                lobbyFrame.updateHistory(packet.getPayload().getAsJsonArray("matches"));
                break;

            case MessageType.ERROR:
                String err = packet.getString("message", "Đã xảy ra lỗi.");
                if (!loggedIn) {
                    loginFrame.setBusy(false);
                    loginFrame.setStatus(err, true);
                } else if (gameFrame.isVisible()) {
                    gameFrame.restoreTurnInteractiveIfNeeded();
                    JOptionPane.showMessageDialog(gameFrame, err, "Thông báo", JOptionPane.WARNING_MESSAGE);
                } else {
                    JOptionPane.showMessageDialog(lobbyFrame, err, "Thông báo", JOptionPane.WARNING_MESSAGE);
                }
                break;

            default:
                break;
        }
    }

    private void handleGameOver(Packet packet) {
        boolean draw = packet.getBoolean("draw", false);
        String winner = packet.getString("winner", "");
        String reason = packet.getString("reason", "Ván đấu đã kết thúc.");

        List<int[]> winningCells = new ArrayList<>();
        if (packet.getPayload().has("winningCells") && packet.getPayload().get("winningCells").isJsonArray()) {
            JsonArray arr = packet.getPayload().getAsJsonArray("winningCells");
            for (JsonElement el : arr) {
                JsonArray pair = el.getAsJsonArray();
                if (pair.size() == 2) {
                    winningCells.add(new int[]{pair.get(0).getAsInt(), pair.get(1).getAsInt()});
                }
            }
        }

        String eloSummary = "";
        if (!draw) {
            String loser = packet.getString("loser", "");
            int wNew = packet.getInt("winnerNewElo", 1000);
            int wDelta = packet.getInt("winnerEloDelta", 0);
            int lNew = packet.getInt("loserNewElo", 1000);
            int lDelta = packet.getInt("loserEloDelta", 0);
            eloSummary = String.format("Elo: %s %d (%+d) | %s %d (%+d)", winner, wNew, wDelta, loser, lNew, lDelta);
        }

        gameFrame.onGameOver(draw, winner, reason, winningCells, eloSummary);
        requestProfile();
    }

    private void handleDisconnect(String reason) {
        loggedIn = false;
        currentUsername = null;
        if (gameFrame.isVisible()) {
            JOptionPane.showMessageDialog(gameFrame, reason, "Mất kết nối", JOptionPane.ERROR_MESSAGE);
            gameFrame.setVisible(false);
        } else if (lobbyFrame.isVisible()) {
            JOptionPane.showMessageDialog(lobbyFrame, reason, "Mất kết nối", JOptionPane.ERROR_MESSAGE);
            lobbyFrame.setVisible(false);
        }
        loginFrame.setBusy(false);
        loginFrame.setStatus(reason, true);
        loginFrame.setVisible(true);
    }
}
