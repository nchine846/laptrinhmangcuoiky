-- ============================================================================
-- CƠ SỞ DỮ LIỆU GAME CỜ CARO ONLINE (CHẠY TRỰC TIẾP TRÊN MYSQL WORKBENCH)
-- ============================================================================
-- Hướng dẫn:
--   1. Mở MySQL Workbench và kết nối tới MySQL Server cục bộ (localhost:3306).
--   2. Chọn File -> Open SQL Script... và mở file caro_db.sql này.
--   3. Nhấn biểu tượng tia sét (Execute) hoặc Ctrl+Shift+Enter để chạy toàn bộ script.
--   4. Kiểm tra ở mục Schemas (nhấn Refresh) sẽ thấy database `caro_db`.
-- ============================================================================

CREATE DATABASE IF NOT EXISTS caro_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE caro_db;

-- ----------------------------------------------------------------------------
-- Bảng 1: users - Lưu thông tin tài khoản, mật khẩu đã băm (BCrypt) và xếp hạng
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS users (
    id INT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    wins INT NOT NULL DEFAULT 0,
    losses INT NOT NULL DEFAULT 0,
    draws INT NOT NULL DEFAULT 0,
    elo INT NOT NULL DEFAULT 1000,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_users_elo (elo DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- Bảng 2: matches - Lưu lịch sử các ván đấu
-- winner_id = NULL nếu ván đấu kết thúc HÒA (DRAW)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS matches (
    id INT AUTO_INCREMENT PRIMARY KEY,
    player_x_id INT NOT NULL,
    player_o_id INT NOT NULL,
    winner_id INT NULL,
    result_type VARCHAR(30) NOT NULL DEFAULT 'FIVE_IN_A_ROW',
    played_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_matches_player_x FOREIGN KEY (player_x_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_matches_player_o FOREIGN KEY (player_o_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_matches_winner FOREIGN KEY (winner_id) REFERENCES users(id) ON DELETE SET NULL,
    INDEX idx_matches_played_at (played_at DESC),
    INDEX idx_matches_player_x (player_x_id),
    INDEX idx_matches_player_o (player_o_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Tạo tài khoản riêng cho CaroServer kết nối (không cần sửa mật khẩu root)
CREATE USER IF NOT EXISTS 'caro_user'@'localhost' IDENTIFIED BY '123456';
GRANT ALL PRIVILEGES ON caro_db.* TO 'caro_user'@'localhost';
FLUSH PRIVILEGES;

-- Kiểm tra lại bảng đã tạo
SHOW TABLES;
DESCRIBE users;
DESCRIBE matches;
