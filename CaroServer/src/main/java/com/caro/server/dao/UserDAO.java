package com.caro.server.dao;

import com.caro.server.model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Tầng DAO - Truy vấn bảng `users` (đăng ký, đăng nhập, cập nhật điểm Elo, bảng xếp hạng).
 */
public class UserDAO {
    private final DatabaseConnection db;

    public UserDAO(DatabaseConnection db) {
        this.db = db;
    }

    public User findByUsername(String username) throws SQLException {
        String sql = "SELECT id, username, password_hash, wins, losses, draws, elo FROM users WHERE username = ?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    public User findById(int id) throws SQLException {
        String sql = "SELECT id, username, password_hash, wins, losses, draws, elo FROM users WHERE id = ?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    public User createUser(String username, String passwordHash) throws SQLException {
        String sql = "INSERT INTO users (username, password_hash, wins, losses, draws, elo) VALUES (?, ?, 0, 0, 0, 1000)";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, username);
            ps.setString(2, passwordHash);
            int affected = ps.executeUpdate();
            if (affected == 0) {
                throw new SQLException("Tạo tài khoản thất bại, không có dòng nào được thêm.");
            }
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    int id = keys.getInt(1);
                    return new User(id, username, passwordHash, 0, 0, 0, 1000);
                }
            }
        }
        throw new SQLException("Tạo tài khoản thất bại, không lấy được ID.");
    }

    /**
     * Cập nhật thành tích (thắng/thua/hòa) và điểm Elo sau một trận đấu.
     */
    public void updateStats(int userId, int winDelta, int lossDelta, int drawDelta, int newElo) throws SQLException {
        String sql = "UPDATE users SET wins = wins + ?, losses = losses + ?, draws = draws + ?, elo = ? WHERE id = ?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, winDelta);
            ps.setInt(2, lossDelta);
            ps.setInt(3, drawDelta);
            ps.setInt(4, Math.max(100, newElo));
            ps.setInt(5, userId);
            ps.executeUpdate();
        }
    }

    /**
     * Lấy danh sách Top người chơi theo điểm Elo giảm dần.
     */
    public List<User> getLeaderboard(int limit) throws SQLException {
        String sql = "SELECT id, username, password_hash, wins, losses, draws, elo "
                + "FROM users ORDER BY elo DESC, wins DESC, id ASC LIMIT ?";
        List<User> list = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    private User mapRow(ResultSet rs) throws SQLException {
        return new User(
                rs.getInt("id"),
                rs.getString("username"),
                rs.getString("password_hash"),
                rs.getInt("wins"),
                rs.getInt("losses"),
                rs.getInt("draws"),
                rs.getInt("elo")
        );
    }
}
