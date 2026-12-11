package com.caro.server.model;

/**
 * DTO tóm tắt thông tin 1 phòng chơi để gửi xuống Sảnh chờ (Lobby).
 */
public class RoomInfo {
    private String roomId;
    private String roomName;
    private String hostName;
    private int playerCount;
    private int maxPlayers;
    private int spectatorCount;
    private int boardSize;
    private int turnSeconds;
    private String gameRule; // FREE_STYLE, BLOCK_TWO_ENDS
    private int eloBet;      // 0 = Elo chuẩn, >0 = mức cược cố định
    private boolean hasPassword;
    private String status;   // WAITING, PLAYING

    public RoomInfo(String roomId, String roomName, String hostName, int playerCount, int maxPlayers,
                    int spectatorCount, int boardSize, int turnSeconds, String gameRule, int eloBet,
                    boolean hasPassword, String status) {
        this.roomId = roomId;
        this.roomName = roomName;
        this.hostName = hostName;
        this.playerCount = playerCount;
        this.maxPlayers = maxPlayers;
        this.spectatorCount = spectatorCount;
        this.boardSize = boardSize;
        this.turnSeconds = turnSeconds;
        this.gameRule = gameRule;
        this.eloBet = eloBet;
        this.hasPassword = hasPassword;
        this.status = status;
    }

    public String getRoomId() {
        return roomId;
    }

    public String getRoomName() {
        return roomName;
    }

    public String getHostName() {
        return hostName;
    }

    public int getPlayerCount() {
        return playerCount;
    }

    public int getMaxPlayers() {
        return maxPlayers;
    }

    public int getSpectatorCount() {
        return spectatorCount;
    }

    public int getBoardSize() {
        return boardSize;
    }

    public int getTurnSeconds() {
        return turnSeconds;
    }

    public String getGameRule() {
        return gameRule;
    }

    public int getEloBet() {
        return eloBet;
    }

    public boolean isHasPassword() {
        return hasPassword;
    }

    public String getStatus() {
        return status;
    }
}
