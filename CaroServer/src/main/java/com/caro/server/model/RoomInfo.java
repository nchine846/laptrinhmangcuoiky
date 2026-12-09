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
    private String status; // WAITING, PLAYING

    public RoomInfo(String roomId, String roomName, String hostName, int playerCount, int maxPlayers, String status) {
        this.roomId = roomId;
        this.roomName = roomName;
        this.hostName = hostName;
        this.playerCount = playerCount;
        this.maxPlayers = maxPlayers;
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

    public String getStatus() {
        return status;
    }
}
