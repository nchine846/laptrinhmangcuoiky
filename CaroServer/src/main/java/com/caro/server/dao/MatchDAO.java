package com.caro.server.dao;

import com.caro.server.model.MatchRecord;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;

/**
 * Tầng DAO - Lưu và truy vấn lịch sử trận đấu trong bảng `matches`.
 */
public class MatchDAO {
    private final DatabaseConnection db;

    public MatchDAO(DatabaseConnection db) {
        this.db = db;
    }

    public void saveMatch(int playerXId, int playerOId, Integer winnerId, String resultType) throws SQLException {
        String sql = "INSERT INTO matches (player_x_id, player_o_id, winner_id, result_type) VALUES (?, ?, ?, ?)";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, playerXId);
            ps.setInt(2, playerOId);
            if (winnerId != null) {
                ps.setInt(3, winnerId);
            } else {
                ps.setNull(3, Types.INTEGER);
            }
            ps.setString(4, resultType != null ? resultType : "FIVE_IN_A_ROW");
            ps.executeUpdate();
        }
    }

    public List<MatchRecord> getRecentMatchesForUser(int userId, int limit) throws SQLException {
        String sql = "SELECT m.id, ux.username AS player_x, uo.username AS player_o, "
                + "uw.username AS winner, m.result_type, m.played_at "
                + "FROM matches m "
                + "JOIN users ux ON m.player_x_id = ux.id "
                + "JOIN users uo ON m.player_o_id = uo.id "
                + "LEFT JOIN users uw ON m.winner_id = uw.id "
                + "WHERE m.player_x_id = ? OR m.player_o_id = ? "
                + "ORDER BY m.played_at DESC LIMIT ?";
        List<MatchRecord> records = new ArrayList<>();
        SimpleDateFormat fmt = new SimpleDateFormat("dd/MM/yyyy HH:mm");
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, userId);
            ps.setInt(3, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp ts = rs.getTimestamp("played_at");
                    String timeStr = ts != null ? fmt.format(ts) : "";
                    String winner = rs.getString("winner");
                    records.add(new MatchRecord(
                            rs.getInt("id"),
                            rs.getString("player_x"),
                            rs.getString("player_o"),
                            winner != null ? winner : "HÒA",
                            rs.getString("result_type"),
                            timeStr
                    ));
                }
            }
        }
        return records;
    }
}
