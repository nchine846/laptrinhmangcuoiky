package com.caro.server.model;

/**
 * DTO hiển thị thông tin lịch sử trận đấu cho Client.
 */
public class MatchRecord {
    private int id;
    private String playerX;
    private String playerO;
    private String winner;
    private String resultType;
    private String playedAt;

    public MatchRecord(int id, String playerX, String playerO, String winner, String resultType, String playedAt) {
        this.id = id;
        this.playerX = playerX;
        this.playerO = playerO;
        this.winner = winner;
        this.resultType = resultType;
        this.playedAt = playedAt;
    }

    public int getId() {
        return id;
    }

    public String getPlayerX() {
        return playerX;
    }

    public String getPlayerO() {
        return playerO;
    }

    public String getWinner() {
        return winner;
    }

    public String getResultType() {
        return resultType;
    }

    public String getPlayedAt() {
        return playedAt;
    }
}
