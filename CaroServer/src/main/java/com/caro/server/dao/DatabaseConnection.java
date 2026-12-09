package com.caro.server.dao;

import com.caro.server.config.ServerConfig;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Tầng DAO - Quản lý kết nối JDBC tới MySQL Server (được quản trị qua MySQL Workbench).
 */
public class DatabaseConnection {
    private final String url;
    private final String username;
    private final String password;

    public DatabaseConnection(ServerConfig config) {
        this.url = config.getDbUrl();
        this.username = config.getDbUsername();
        this.password = config.getDbPassword();
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("Không tìm thấy MySQL JDBC Driver (com.mysql.cj.jdbc.Driver)", e);
        }
    }

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, username, password);
    }

    public boolean testConnection() {
        try (Connection conn = getConnection()) {
            return conn != null && !conn.isClosed();
        } catch (SQLException e) {
            System.err.println("[DB] Kết nối MySQL thất bại: " + e.getMessage());
            System.err.println("[DB] Hãy kiểm tra dịch vụ MySQL đã chạy, script database/caro_db.sql đã chạy trên MySQL Workbench, và thông tin trong server.properties là chính xác.");
            return false;
        }
    }
}
