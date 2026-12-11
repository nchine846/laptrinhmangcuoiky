package com.caro.server.service;

import com.caro.server.dao.MatchDAO;
import com.caro.server.dao.UserDAO;
import com.caro.server.model.RoomInfo;
import com.caro.server.model.User;
import com.caro.server.network.ClientHandler;
import com.caro.server.protocol.MessageType;
import com.caro.server.protocol.Packet;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Đại diện cho một phòng chơi Cờ Caro (tối đa 2 người chơi X/O + không giới hạn khán giả theo dõi).
 * Hỗ trợ: tùy chỉnh bàn cờ/thời gian/mật khẩu, bộ đếm giờ lượt, gợi ý nước đi (2 lần/trận),
 * theo dõi trực tiếp (Spectator), chat, đầu hàng, rớt mạng và chơi lại.
 */
public class GameRoom {
    public static final int MAX_HINTS_PER_MATCH = 2;

    public enum Status {
        WAITING,
        PLAYING,
        FINISHED
    }

    private static class MoveSnapshot {
        final int row;
        final int col;
        final char symbol;

        MoveSnapshot(int row, int col, char symbol) {
            this.row = row;
            this.col = col;
            this.symbol = symbol;
        }
    }

    private final String roomId;
    private final String roomName;
    private final int boardSize;
    private final int turnSeconds;
    private final GameEngine.GameRule gameRule;
    private final int eloBet; // 0 = tính Elo chuẩn (K=32), >0 = mức cược cố định
    private final String password; // null hoặc rỗng = phòng công khai
    private final GameEngine engine;
    private final UserDAO userDAO;
    private final MatchDAO matchDAO;
    private final ScheduledExecutorService scheduler;

    private ClientHandler playerX;
    private ClientHandler playerO;
    private final Set<ClientHandler> spectators = new LinkedHashSet<>();
    private final List<MoveSnapshot> moveHistory = new ArrayList<>();
    private Status status = Status.WAITING;

    private int hintsRemainingX = MAX_HINTS_PER_MATCH;
    private int hintsRemainingO = MAX_HINTS_PER_MATCH;

    private ScheduledFuture<?> turnTimerTask;
    private int remainingSeconds;
    private ClientHandler rematchRequester;

    public GameRoom(String roomId, String roomName, ClientHandler host, int boardSize, int turnSeconds,
                    GameEngine.GameRule gameRule, int eloBet, String password,
                    UserDAO userDAO, MatchDAO matchDAO, ScheduledExecutorService scheduler) {
        this.roomId = roomId;
        this.roomName = roomName;
        this.playerX = host;
        this.boardSize = boardSize;
        this.turnSeconds = turnSeconds;
        this.gameRule = gameRule != null ? gameRule : GameEngine.GameRule.FREE_STYLE;
        this.eloBet = Math.max(0, eloBet);
        this.password = (password != null && !password.trim().isEmpty()) ? password.trim() : "";
        this.engine = new GameEngine(boardSize, this.gameRule);
        this.userDAO = userDAO;
        this.matchDAO = matchDAO;
        this.scheduler = scheduler;
    }

    public GameEngine.GameRule getGameRule() {
        return gameRule;
    }

    public int getEloBet() {
        return eloBet;
    }

    public String getRoomId() {
        return roomId;
    }

    public String getRoomName() {
        return roomName;
    }

    public boolean hasPassword() {
        return !password.isEmpty();
    }

    public boolean checkPassword(String inputPassword) {
        if (password.isEmpty()) {
            return true;
        }
        return inputPassword != null && password.equals(inputPassword.trim());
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

    public synchronized boolean isSpectator(ClientHandler handler) {
        return spectators.contains(handler);
    }

    public synchronized RoomInfo toRoomInfo() {
        int count = (playerX != null ? 1 : 0) + (playerO != null ? 1 : 0);
        String hostName = playerX != null && playerX.getCurrentUser() != null
                ? playerX.getCurrentUser().getUsername()
                : (playerO != null && playerO.getCurrentUser() != null ? playerO.getCurrentUser().getUsername() : "N/A");
        String statusText = (status == Status.PLAYING) ? "PLAYING" : "WAITING";
        return new RoomInfo(roomId, roomName, hostName, count, 2,
                spectators.size(), boardSize, turnSeconds, gameRule.name(), eloBet, hasPassword(), statusText);
    }

    /**
     * Đồng bộ hóa khi người chơi thứ 2 vào phòng để chống Race Condition.
     */
    public synchronized boolean join(ClientHandler guest) {
        if (!isJoinable()) {
            return false;
        }
        if (guest == playerX || spectators.contains(guest)) {
            return false;
        }
        this.playerO = guest;
        guest.setCurrentRoom(this);
        return true;
    }

    /**
     * Thêm người xem trực tiếp (Spectator) vào phòng mà không ảnh hưởng 2 người đang chơi.
     */
    public synchronized boolean addSpectator(ClientHandler spectator) {
        if (spectator == null || spectator == playerX || spectator == playerO || isEmpty()) {
            return false;
        }
        spectators.add(spectator);
        spectator.setCurrentRoom(this);
        sendSpectateSnapshot(spectator);
        broadcast(new Packet(MessageType.CHAT_MESSAGE)
                .put("roomId", roomId)
                .put("sender", "Hệ thống")
                .put("message", spectator.getCurrentUser().getUsername() + " đang theo dõi trận đấu (" + spectators.size() + " khán giả)."));
        return true;
    }

    private void sendSpectateSnapshot(ClientHandler spectator) {
        User userX = playerX != null ? playerX.getCurrentUser() : null;
        User userO = playerO != null ? playerO.getCurrentUser() : null;

        Packet p = new Packet(MessageType.SPECTATE_START)
                .put("roomId", roomId)
                .put("roomName", roomName)
                .put("boardSize", boardSize)
                .put("turnSeconds", turnSeconds)
                .put("gameRule", gameRule.name())
                .put("eloBet", eloBet)
                .put("remainingSeconds", status == Status.PLAYING ? remainingSeconds : turnSeconds)
                .put("status", status.name())
                .put("currentTurn", status == Status.PLAYING ? String.valueOf(engine.getCurrentTurn()) : "")
                .put("playerX", userX != null ? userX.getUsername() : "Đang chờ...")
                .put("playerXElo", userX != null ? userX.getElo() : 0)
                .put("playerO", userO != null ? userO.getUsername() : "Đang chờ...")
                .put("playerOElo", userO != null ? userO.getElo() : 0)
                .put("spectatorCount", spectators.size());

        JsonArray movesArr = new JsonArray();
        for (MoveSnapshot m : moveHistory) {
            JsonObject obj = new JsonObject();
            obj.addProperty("row", m.row);
            obj.addProperty("col", m.col);
            obj.addProperty("symbol", String.valueOf(m.symbol));
            movesArr.add(obj);
        }
        p.getPayload().add("moves", movesArr);
        spectator.sendPacket(p);
    }

    /**
     * Bắt đầu ván đấu khi đã đủ 2 người chơi.
     */
    public synchronized void startMatch() {
        if (playerX == null || playerO == null) {
            return;
        }
        engine.reset();
        moveHistory.clear();
        hintsRemainingX = MAX_HINTS_PER_MATCH;
        hintsRemainingO = MAX_HINTS_PER_MATCH;
        status = Status.PLAYING;
        rematchRequester = null;

        User userX = playerX.getCurrentUser();
        User userO = playerO.getCurrentUser();

        sendGameStart(playerX, "X", userX, userO);
        sendGameStart(playerO, "O", userX, userO);
        for (ClientHandler spec : spectators) {
            sendSpectateSnapshot(spec);
        }

        startTurnTimer();
    }

    private void sendGameStart(ClientHandler target, String yourSymbol, User userX, User userO) {
        Packet p = new Packet(MessageType.GAME_START)
                .put("roomId", roomId)
                .put("roomName", roomName)
                .put("boardSize", boardSize)
                .put("turnSeconds", turnSeconds)
                .put("gameRule", gameRule.name())
                .put("eloBet", eloBet)
                .put("maxHints", MAX_HINTS_PER_MATCH)
                .put("yourSymbol", yourSymbol)
                .put("currentTurn", "X")
                .put("playerX", userX.getUsername())
                .put("playerXElo", userX.getElo())
                .put("playerO", userO.getUsername())
                .put("playerOElo", userO.getElo());
        target.sendPacket(p);
    }

    public synchronized void handleMove(ClientHandler sender, int row, int col) {
        if (spectators.contains(sender)) {
            sender.sendPacket(Packet.error("Bạn đang ở chế độ theo dõi, không thể đánh cờ."));
            return;
        }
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

        moveHistory.add(new MoveSnapshot(row, col, symbol));
        String nextTurnStr = result.getNextTurn() == GameEngine.EMPTY ? "" : String.valueOf(result.getNextTurn());

        // Gửi xác nhận nước đi cho người đánh
        Packet ack = new Packet(MessageType.MOVE_ACK)
                .put("roomId", roomId)
                .put("row", row)
                .put("col", col)
                .put("symbol", String.valueOf(symbol))
                .put("nextTurn", nextTurnStr);
        sender.sendPacket(ack);

        // Gửi nước đi cho đối thủ và toàn bộ khán giả đang theo dõi
        Packet oppMove = new Packet(MessageType.OPPONENT_MOVE)
                .put("roomId", roomId)
                .put("row", row)
                .put("col", col)
                .put("symbol", String.valueOf(symbol))
                .put("nextTurn", nextTurnStr);
        ClientHandler opponent = getOpponentOf(sender);
        if (opponent != null) {
            opponent.sendPacket(oppMove);
        }
        for (ClientHandler spec : spectators) {
            spec.sendPacket(oppMove);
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

    /**
     * Xử lý yêu cầu gợi ý nước đi (tối đa 2 lần/trận cho mỗi người chơi, chỉ gửi riêng cho người yêu cầu).
     */
    public synchronized void handleHintRequest(ClientHandler sender) {
        if (spectators.contains(sender)) {
            sender.sendPacket(Packet.error("Khán giả không thể sử dụng nút gợi ý."));
            return;
        }
        if (status != Status.PLAYING) {
            sender.sendPacket(Packet.error("Chỉ có thể dùng gợi ý khi ván đấu đang diễn ra."));
            return;
        }
        char symbol = getSymbolOf(sender);
        if (symbol == GameEngine.EMPTY) {
            return;
        }
        if (engine.getCurrentTurn() != symbol) {
            sender.sendPacket(Packet.error("Chỉ có thể dùng gợi ý khi đang tới lượt của bạn."));
            return;
        }

        int remaining = (symbol == GameEngine.SYMBOL_X) ? hintsRemainingX : hintsRemainingO;
        if (remaining <= 0) {
            sender.sendPacket(Packet.error("Bạn đã hết lượt gợi ý trong trận đấu này (tối đa " + MAX_HINTS_PER_MATCH + " lần/trận)."));
            return;
        }

        int[] bestMove = engine.suggestBestMove(symbol);
        if (bestMove == null) {
            sender.sendPacket(Packet.error("Không tìm thấy nước đi gợi ý hợp lệ."));
            return;
        }

        if (symbol == GameEngine.SYMBOL_X) {
            hintsRemainingX--;
            remaining = hintsRemainingX;
        } else {
            hintsRemainingO--;
            remaining = hintsRemainingO;
        }

        sender.sendPacket(new Packet(MessageType.HINT_RESPONSE)
                .put("roomId", roomId)
                .put("row", bestMove[0])
                .put("col", bestMove[1])
                .put("remainingHints", remaining)
                .put("maxHints", MAX_HINTS_PER_MATCH));
    }

    public synchronized void handleChat(ClientHandler sender, String message) {
        boolean isSpec = spectators.contains(sender);
        if (sender != playerX && sender != playerO && !isSpec) {
            return;
        }
        if (message == null || message.trim().isEmpty()) {
            return;
        }
        String cleanMsg = message.trim();
        if (cleanMsg.length() > 300) {
            cleanMsg = cleanMsg.substring(0, 300);
        }
        String displaySender = isSpec
                ? "[Khán giả] " + sender.getCurrentUser().getUsername()
                : sender.getCurrentUser().getUsername();
        Packet chat = new Packet(MessageType.CHAT_MESSAGE)
                .put("roomId", roomId)
                .put("sender", displaySender)
                .put("message", cleanMsg);
        broadcast(chat);
    }

    public synchronized void handleSurrender(ClientHandler sender) {
        if (spectators.contains(sender)) {
            return;
        }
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
        if (spectators.contains(sender)) {
            return;
        }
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
            swapPlayersAndRestart();
            return;
        }
        rematchRequester = sender;
        opponent.sendPacket(new Packet(MessageType.REMATCH_OFFER)
                .put("roomId", roomId)
                .put("from", sender.getCurrentUser().getUsername()));
    }

    public synchronized void handleRematchResponse(ClientHandler sender, boolean accepted) {
        if (spectators.contains(sender)) {
            return;
        }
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
        ClientHandler temp = playerX;
        playerX = playerO;
        playerO = temp;
        startMatch();
    }

    /**
     * Xử lý khi người chơi hoặc khán giả rời phòng chủ động hoặc mất kết nối đột ngột.
     * Trả về true nếu phòng không còn người chơi nào và cần hủy bỏ.
     */
    public synchronized boolean handlePlayerExit(ClientHandler leaver, boolean disconnected) {
        // Nếu là khán giả rời đi -> chỉ gỡ khỏi danh sách khán giả, không ảnh hưởng trận đấu
        if (spectators.remove(leaver)) {
            leaver.setCurrentRoom(null);
            if (!isEmpty() && leaver.getCurrentUser() != null) {
                broadcast(new Packet(MessageType.CHAT_MESSAGE)
                        .put("roomId", roomId)
                        .put("sender", "Hệ thống")
                        .put("message", leaver.getCurrentUser().getUsername() + " đã ngừng theo dõi trận đấu."));
            }
            return isEmpty();
        }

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
            if (playerX == null && playerO != null) {
                playerX = playerO;
                playerO = null;
            }
            if (!wasPlaying) {
                status = Status.WAITING;
                broadcast(new Packet(MessageType.CHAT_MESSAGE)
                        .put("roomId", roomId)
                        .put("sender", "Hệ thống")
                        .put("message", "Đối thủ đã rời phòng."));
            }
        } else if (!spectators.isEmpty()) {
            // Không còn người chơi nào -> đưa tất cả khán giả về sảnh chờ
            for (ClientHandler spec : new ArrayList<>(spectators)) {
                spec.setCurrentRoom(null);
                spec.sendPacket(new Packet(MessageType.ROOM_LEFT)
                        .put("roomId", roomId)
                        .put("message", "Phòng chơi đã đóng do cả 2 người chơi đã rời đi."));
            }
            spectators.clear();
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

        int winOldElo = winUser.getElo();
        int loseOldElo = loseUser.getElo();
        int winNewElo;
        int loseNewElo;
        if (eloBet > 0) {
            // Cược Elo cố định: người thắng +eloBet, người thua -eloBet (tối thiểu giữ 100 Elo)
            winNewElo = winOldElo + eloBet;
            loseNewElo = Math.max(100, loseOldElo - eloBet);
        } else {
            int[] newElos = EloCalculator.calculate(winOldElo, loseOldElo, 1.0);
            winNewElo = newElos[0];
            loseNewElo = newElos[1];
        }

        winUser.setWins(winUser.getWins() + 1);
        winUser.setElo(winNewElo);
        loseUser.setLosses(loseUser.getLosses() + 1);
        loseUser.setElo(loseNewElo);

        try {
            userDAO.updateStats(winUser.getId(), 1, 0, 0, winNewElo);
            userDAO.updateStats(loseUser.getId(), 0, 1, 0, loseNewElo);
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
                .put("eloBet", eloBet)
                .put("winnerNewElo", winNewElo)
                .put("winnerEloDelta", winNewElo - winOldElo)
                .put("loserNewElo", loseNewElo)
                .put("loserEloDelta", loseNewElo - loseOldElo);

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

        int newEloX = userX.getElo();
        int newEloO = userO.getElo();
        if (eloBet == 0) {
            int[] newElos = EloCalculator.calculate(userX.getElo(), userO.getElo(), 0.5);
            newEloX = newElos[0];
            newEloO = newElos[1];
        }
        userX.setDraws(userX.getDraws() + 1);
        userX.setElo(newEloX);
        userO.setDraws(userO.getDraws() + 1);
        userO.setElo(newEloO);

        try {
            userDAO.updateStats(userX.getId(), 0, 0, 1, newEloX);
            userDAO.updateStats(userO.getId(), 0, 0, 1, newEloO);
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
        for (ClientHandler spec : spectators) {
            spec.sendPacket(packet);
        }
    }
}
