package com.caro.server.service;

import com.caro.server.dao.MatchDAO;
import com.caro.server.dao.UserDAO;
import com.caro.server.model.RoomInfo;
import com.caro.server.model.User;
import com.caro.server.network.ClientHandler;
import com.caro.server.protocol.MessageType;
import com.caro.server.protocol.Packet;
import com.google.gson.JsonArray;

import java.sql.SQLException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Đại diện cho một phòng chơi Cờ Caro (tối đa 2 người chơi: X và O).
 * Quản lý đồng bộ hóa nước đi, bộ đếm giờ mỗi lượt (Turn Timer), chat, đầu hàng, rớt mạng và chơi lại.
 */
public class GameRoom {
    public enum Status {
        WAITING,
        PLAYING,
        FINISHED
    }

    private final String roomId;
    private final String roomName;
    private final int boardSize;
    private final int turnSeconds;
    private final GameEngine engine;
    private final UserDAO userDAO;
    private final MatchDAO matchDAO;
    private final ScheduledExecutorService scheduler;

    private ClientHandler playerX;
    private ClientHandler playerO;
    private Status status = Status.WAITING;

    private ScheduledFuture<?> turnTimerTask;
    private int remainingSeconds;
    private ClientHandler rematchRequester;

    public GameRoom(String roomId, String roomName, ClientHandler host, int boardSize, int turnSeconds,
                    UserDAO userDAO, MatchDAO matchDAO, ScheduledExecutorService scheduler) {
        this.roomId = roomId;
        this.roomName = roomName;
        this.playerX = host;
        this.boardSize = boardSize;
        this.turnSeconds = turnSeconds;
        this.engine = new GameEngine(boardSize);
        this.userDAO = userDAO;
        this.matchDAO = matchDAO;
        this.scheduler = scheduler;
    }

    public String getRoomId() {
        return roomId;
    }

    public String getRoomName() {
        return roomName;
    }

    public synchronized Status getStatus() {
        return status;
    }

    public synchronized boolean isEmpty() {
        return playerX == null && playerO == null;
    }

    public synchronized boolean isJoinable() {
        return status == Status.WAITING && playerX != null && playerO == null;
    }

    public synchronized RoomInfo toRoomInfo() {
        int count = (playerX != null ? 1 : 0) + (playerO != null ? 1 : 0);
        String hostName = playerX != null && playerX.getCurrentUser() != null
                ? playerX.getCurrentUser().getUsername()
                : (playerO != null && playerO.getCurrentUser() != null ? playerO.getCurrentUser().getUsername() : "N/A");
        String statusText = (status == Status.PLAYING) ? "PLAYING" : "WAITING";
        return new RoomInfo(roomId, roomName, hostName, count, 2, statusText);
    }

    /**
     * Đồng bộ hóa khi người chơi thứ 2 vào phòng để chống Race Condition.
     */
    public synchronized boolean join(ClientHandler guest) {
        if (!isJoinable()) {
            return false;
        }
        if (guest == playerX) {
            return false;
        }
        this.playerO = guest;
        guest.setCurrentRoom(this);
        return true;
    }

    /**
     * Bắt đầu ván đấu khi đã đủ 2 người chơi.
     */
    public synchronized void startMatch() {
        if (playerX == null || playerO == null) {
            return;
        }
        engine.reset();
        status = Status.PLAYING;
        rematchRequester = null;

        User userX = playerX.getCurrentUser();
        User userO = playerO.getCurrentUser();

        sendGameStart(playerX, "X", userX, userO);
        sendGameStart(playerO, "O", userX, userO);

        startTurnTimer();
    }

    private void sendGameStart(ClientHandler target, String yourSymbol, User userX, User userO) {
        Packet p = new Packet(MessageType.GAME_START)
                .put("roomId", roomId)
                .put("roomName", roomName)
                .put("boardSize", boardSize)
                .put("turnSeconds", turnSeconds)
                .put("yourSymbol", yourSymbol)
                .put("currentTurn", "X")
                .put("playerX", userX.getUsername())
                .put("playerXElo", userX.getElo())
                .put("playerO", userO.getUsername())
                .put("playerOElo", userO.getElo());
        target.sendPacket(p);
    }

    public synchronized void handleMove(ClientHandler sender, int row, int col) {
        if (status != Status.PLAYING) {
            sender.sendPacket(Packet.error("Ván đấu chưa bắt đầu hoặc đã kết thúc."));
            return;
        }

        char symbol = getSymbolOf(sender);
        if (symbol == GameEngine.EMPTY) {
            sender.sendPacket(Packet.error("Bạn không thuộc phòng chơi này."));
            return;
        }

        GameEngine.MoveResult result = engine.makeMove(row, col, symbol);
        if (!result.isValid()) {
            sender.sendPacket(Packet.error(result.getErrorMessage()));
            return;
        }

        String nextTurnStr = result.getNextTurn() == GameEngine.EMPTY ? "" : String.valueOf(result.getNextTurn());

        // Gửi xác nhận nước đi cho người đánh
        Packet ack = new Packet(MessageType.MOVE_ACK)
                .put("roomId", roomId)
                .put("row", row)
                .put("col", col)
                .put("symbol", String.valueOf(symbol))
                .put("nextTurn", nextTurnStr);
        sender.sendPacket(ack);

        // Gửi nước đi cho đối thủ
        ClientHandler opponent = getOpponentOf(sender);
        if (opponent != null) {
            Packet oppMove = new Packet(MessageType.OPPONENT_MOVE)
                    .put("roomId", roomId)
                    .put("row", row)
                    .put("col", col)
                    .put("symbol", String.valueOf(symbol))
                    .put("nextTurn", nextTurnStr);
            opponent.sendPacket(oppMove);
        }

        if (result.isWin()) {
            finishGame(sender, opponent, "FIVE_IN_A_ROW",
                    sender.getCurrentUser().getUsername() + " chiến thắng với 5 quân liên tiếp!",
                    result.getWinningCells());
        } else if (result.isDraw()) {
            finishDraw("Bàn cờ đã đầy — Ván đấu kết thúc HÒA!");
        } else {
            startTurnTimer();
        }
    }

    public synchronized void handleChat(ClientHandler sender, String message) {
        if (sender != playerX && sender != playerO) {
            return;
        }
        if (message == null || message.trim().isEmpty()) {
            return;
        }
        String cleanMsg = message.trim();
        if (cleanMsg.length() > 300) {
            cleanMsg = cleanMsg.substring(0, 300);
        }
        Packet chat = new Packet(MessageType.CHAT_MESSAGE)
                .put("roomId", roomId)
                .put("sender", sender.getCurrentUser().getUsername())
                .put("message", cleanMsg);
        broadcast(chat);
    }

    public synchronized void handleSurrender(ClientHandler sender) {
        if (status != Status.PLAYING) {
            sender.sendPacket(Packet.error("Không thể đầu hàng khi ván đấu chưa diễn ra."));
            return;
        }
        ClientHandler opponent = getOpponentOf(sender);
        if (opponent != null) {
            finishGame(opponent, sender, "SURRENDER",
                    sender.getCurrentUser().getUsername() + " đã đầu hàng!",
                    Collections.emptyList());
        }
    }

    public synchronized void handleRematchRequest(ClientHandler sender) {
        if (status != Status.FINISHED) {
            sender.sendPacket(Packet.error("Chỉ có thể xin chơi lại sau khi ván đấu kết thúc."));
            return;
        }
        ClientHandler opponent = getOpponentOf(sender);
        if (opponent == null) {
            sender.sendPacket(Packet.error("Đối thủ đã rời phòng."));
            return;
        }
        if (rematchRequester != null && rematchRequester != sender) {
            // Cả 2 cùng yêu cầu chơi lại -> bắt đầu ngay
            swapPlayersAndRestart();
            return;
        }
        rematchRequester = sender;
        opponent.sendPacket(new Packet(MessageType.REMATCH_OFFER)
                .put("roomId", roomId)
                .put("from", sender.getCurrentUser().getUsername()));
    }

    public synchronized void handleRematchResponse(ClientHandler sender, boolean accepted) {
        if (status != Status.FINISHED || rematchRequester == null || rematchRequester == sender) {
            return;
        }
        ClientHandler requester = rematchRequester;
        rematchRequester = null;

        if (accepted) {
            swapPlayersAndRestart();
        } else {
            requester.sendPacket(new Packet(MessageType.REMATCH_DECLINED)
                    .put("roomId", roomId)
                    .put("message", sender.getCurrentUser().getUsername() + " đã từ chối chơi lại."));
        }
    }

    private void swapPlayersAndRestart() {
        // Đổi quân X <-> O cho công bằng ở ván tiếp theo
        ClientHandler temp = playerX;
        playerX = playerO;
        playerO = temp;
        startMatch();
    }

    /**
     * Xử lý khi người chơi rời phòng chủ động hoặc mất kết nối đột ngột.
     * Trả về true nếu phòng đã trống và cần hủy bỏ.
     */
    public synchronized boolean handlePlayerExit(ClientHandler leaver, boolean disconnected) {
        boolean wasPlaying = (status == Status.PLAYING);
        ClientHandler remaining = getOpponentOf(leaver);

        if (wasPlaying && remaining != null) {
            String reasonType = disconnected ? "DISCONNECT" : "LEAVE";
            String reasonText = disconnected
                    ? leaver.getCurrentUser().getUsername() + " bị mất kết nối giữa ván!"
                    : leaver.getCurrentUser().getUsername() + " đã rời phòng giữa ván!";
            finishGame(remaining, leaver, reasonType, reasonText, Collections.emptyList());
        } else {
            cancelTurnTimer();
        }

        if (leaver == playerX) {
            playerX = null;
        } else if (leaver == playerO) {
            playerO = null;
        }
        leaver.setCurrentRoom(null);
        rematchRequester = null;

        if (remaining != null) {
            // Nếu phòng vẫn còn 1 người và không còn đang chơi, chuyển người còn lại làm chủ phòng (X) ở trạng thái WAITING
            if (playerX == null && playerO != null) {
                playerX = playerO;
                playerO = null;
            }
            if (!wasPlaying) {
                status = Status.WAITING;
                remaining.sendPacket(new Packet(MessageType.CHAT_MESSAGE)
                        .put("roomId", roomId)
                        .put("sender", "Hệ thống")
                        .put("message", "Đối thủ đã rời phòng."));
            }
        }

        return isEmpty();
    }

    private void startTurnTimer() {
        cancelTurnTimer();
        remainingSeconds = turnSeconds;
        broadcastTurnTimer();

        turnTimerTask = scheduler.scheduleAtFixedRate(this::onTimerTick, 1, 1, TimeUnit.SECONDS);
    }

    private synchronized void onTimerTick() {
        if (status != Status.PLAYING) {
            cancelTurnTimer();
            return;
        }
        remainingSeconds--;
        if (remainingSeconds <= 0) {
            remainingSeconds = 0;
            broadcastTurnTimer();
            char timedOutSymbol = engine.getCurrentTurn();
            ClientHandler loser = (timedOutSymbol == GameEngine.SYMBOL_X) ? playerX : playerO;
            ClientHandler winner = (timedOutSymbol == GameEngine.SYMBOL_X) ? playerO : playerX;
            if (winner != null && loser != null) {
                finishGame(winner, loser, "TIMEOUT",
                        loser.getCurrentUser().getUsername() + " đã hết thời gian suy nghĩ (" + turnSeconds + "s)!",
                        Collections.emptyList());
            } else {
                cancelTurnTimer();
            }
        } else {
            broadcastTurnTimer();
        }
    }

    private void broadcastTurnTimer() {
        Packet timerPacket = new Packet(MessageType.TURN_TIMER)
                .put("roomId", roomId)
                .put("currentTurn", String.valueOf(engine.getCurrentTurn()))
                .put("remainingSeconds", remainingSeconds);
        broadcast(timerPacket);
    }

    private void cancelTurnTimer() {
        if (turnTimerTask != null) {
            turnTimerTask.cancel(false);
            turnTimerTask = null;
        }
    }

    private void finishGame(ClientHandler winner, ClientHandler loser, String resultType,
                            String reason, List<int[]> winningCells) {
        cancelTurnTimer();
        engine.markFinished();
        status = Status.FINISHED;

        User winUser = winner.getCurrentUser();
        User loseUser = loser.getCurrentUser();
        User userX = playerX != null ? playerX.getCurrentUser() : winUser;
        User userO = playerO != null ? playerO.getCurrentUser() : loseUser;

        int[] newElos = EloCalculator.calculate(winUser.getElo(), loseUser.getElo(), 1.0);
        int winOldElo = winUser.getElo();
        int loseOldElo = loseUser.getElo();

        winUser.setWins(winUser.getWins() + 1);
        winUser.setElo(newElos[0]);
        loseUser.setLosses(loseUser.getLosses() + 1);
        loseUser.setElo(newElos[1]);

        try {
            userDAO.updateStats(winUser.getId(), 1, 0, 0, newElos[0]);
            userDAO.updateStats(loseUser.getId(), 0, 1, 0, newElos[1]);
            matchDAO.saveMatch(userX.getId(), userO.getId(), winUser.getId(), resultType);
        } catch (SQLException e) {
            System.err.println("[GameRoom] Lỗi cập nhật CSDL sau ván đấu phòng " + roomId + ": " + e.getMessage());
        }

        Packet gameOver = new Packet(MessageType.GAME_OVER)
                .put("roomId", roomId)
                .put("draw", false)
                .put("winner", winUser.getUsername())
                .put("loser", loseUser.getUsername())
                .put("resultType", resultType)
                .put("reason", reason)
                .put("winnerNewElo", newElos[0])
                .put("winnerEloDelta", newElos[0] - winOldElo)
                .put("loserNewElo", newElos[1])
                .put("loserEloDelta", newElos[1] - loseOldElo);

        JsonArray winArray = new JsonArray();
        for (int[] cell : winningCells) {
            JsonArray pair = new JsonArray();
            pair.add(cell[0]);
            pair.add(cell[1]);
            winArray.add(pair);
        }
        gameOver.getPayload().add("winningCells", winArray);

        broadcast(gameOver);
    }

    private void finishDraw(String reason) {
        cancelTurnTimer();
        engine.markFinished();
        status = Status.FINISHED;

        User userX = playerX.getCurrentUser();
        User userO = playerO.getCurrentUser();

        int[] newElos = EloCalculator.calculate(userX.getElo(), userO.getElo(), 0.5);
        userX.setDraws(userX.getDraws() + 1);
        userX.setElo(newElos[0]);
        userO.setDraws(userO.getDraws() + 1);
        userO.setElo(newElos[1]);

        try {
            userDAO.updateStats(userX.getId(), 0, 0, 1, newElos[0]);
            userDAO.updateStats(userO.getId(), 0, 0, 1, newElos[1]);
            matchDAO.saveMatch(userX.getId(), userO.getId(), null, "DRAW");
        } catch (SQLException e) {
            System.err.println("[GameRoom] Lỗi lưu kết quả hòa phòng " + roomId + ": " + e.getMessage());
        }

        Packet gameOver = new Packet(MessageType.GAME_OVER)
                .put("roomId", roomId)
                .put("draw", true)
                .put("winner", "")
                .put("resultType", "DRAW")
                .put("reason", reason);
        gameOver.getPayload().add("winningCells", new JsonArray());
        broadcast(gameOver);
    }

    private char getSymbolOf(ClientHandler handler) {
        if (handler == playerX) return GameEngine.SYMBOL_X;
        if (handler == playerO) return GameEngine.SYMBOL_O;
        return GameEngine.EMPTY;
    }

    private ClientHandler getOpponentOf(ClientHandler handler) {
        if (handler == playerX) return playerO;
        if (handler == playerO) return playerX;
        return null;
    }

    private void broadcast(Packet packet) {
        if (playerX != null) {
            playerX.sendPacket(packet);
        }
        if (playerO != null) {
            playerO.sendPacket(packet);
        }
    }
}
