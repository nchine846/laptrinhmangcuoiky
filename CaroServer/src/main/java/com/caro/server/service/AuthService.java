package com.caro.server.service;

import com.caro.server.dao.UserDAO;
import com.caro.server.model.User;
import com.caro.server.network.ClientHandler;
import org.mindrot.jbcrypt.BCrypt;

import java.sql.SQLException;
import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tầng Service - Xử lý đăng ký, đăng nhập (mã hóa BCrypt) và quản lý danh sách người chơi online.
 */
public class AuthService {
    private final UserDAO userDAO;
    private final ConcurrentHashMap<Integer, ClientHandler> onlineUsers = new ConcurrentHashMap<>();

    public AuthService(UserDAO userDAO) {
        this.userDAO = userDAO;
    }

    public AuthResult register(String username, String password) {
        if (username == null || password == null) {
            return AuthResult.fail("Tên đăng nhập và mật khẩu không được để trống.");
        }
        String trimmedUser = username.trim();
        if (!trimmedUser.matches("^[a-zA-Z0-9_]{3,20}$")) {
            return AuthResult.fail("Tên đăng nhập phải dài 3-20 ký tự, chỉ gồm chữ cái, số hoặc dấu gạch dưới.");
        }
        if (password.length() < 4 || password.length() > 64) {
            return AuthResult.fail("Mật khẩu phải dài từ 4 đến 64 ký tự.");
        }

        try {
            User existing = userDAO.findByUsername(trimmedUser);
            if (existing != null) {
                return AuthResult.fail("Tên đăng nhập '" + trimmedUser + "' đã tồn tại.");
            }
            String hashed = BCrypt.hashpw(password, BCrypt.gensalt(10));
            User created = userDAO.createUser(trimmedUser, hashed);
            return AuthResult.ok(created);
        } catch (SQLException e) {
            return AuthResult.fail("Lỗi cơ sở dữ liệu khi đăng ký: " + e.getMessage());
        }
    }

    public AuthResult login(String username, String password, ClientHandler handler) {
        if (username == null || password == null || username.trim().isEmpty()) {
            return AuthResult.fail("Vui lòng nhập đầy đủ tên đăng nhập và mật khẩu.");
        }
        String trimmedUser = username.trim();
        try {
            User user = userDAO.findByUsername(trimmedUser);
            if (user == null || !BCrypt.checkpw(password, user.getPasswordHash())) {
                return AuthResult.fail("Sai tên đăng nhập hoặc mật khẩu.");
            }

            ClientHandler existingSession = onlineUsers.putIfAbsent(user.getId(), handler);
            if (existingSession != null && existingSession != handler) {
                return AuthResult.fail("Tài khoản này đang được đăng nhập ở thiết bị khác.");
            }
            return AuthResult.ok(user);
        } catch (SQLException e) {
            return AuthResult.fail("Lỗi cơ sở dữ liệu khi đăng nhập: " + e.getMessage());
        }
    }

    public void logout(User user, ClientHandler handler) {
        if (user != null) {
            onlineUsers.remove(user.getId(), handler);
        }
    }

    public Collection<ClientHandler> getOnlineClients() {
        return onlineUsers.values();
    }

    public int getOnlineCount() {
        return onlineUsers.size();
    }

    public User reloadUser(int userId) {
        try {
            return userDAO.findById(userId);
        } catch (SQLException e) {
            System.err.println("[AuthService] Không thể tải lại thông tin user #" + userId + ": " + e.getMessage());
            return null;
        }
    }

    public static class AuthResult {
        private final boolean success;
        private final String message;
        private final User user;

        private AuthResult(boolean success, String message, User user) {
            this.success = success;
            this.message = message;
            this.user = user;
        }

        public static AuthResult ok(User user) {
            return new AuthResult(true, null, user);
        }

        public static AuthResult fail(String message) {
            return new AuthResult(false, message, null);
        }

        public boolean isSuccess() {
            return success;
        }

        public String getMessage() {
            return message;
        }

        public User getUser() {
            return user;
        }
    }
}
