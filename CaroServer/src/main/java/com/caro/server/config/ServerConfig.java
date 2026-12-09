package com.caro.server.config;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Đọc cấu hình Server và MySQL từ file server.properties.
 * Ưu tiên file ./server.properties đặt cạnh file JAR (dễ chỉnh mật khẩu MySQL Workbench),
 * nếu không có sẽ đọc từ classpath resources/server.properties.
 */
public class ServerConfig {
    private final Properties props = new Properties();

    public ServerConfig() {
        File externalFile = new File("server.properties");
        if (externalFile.exists() && externalFile.isFile()) {
            try (InputStream in = new FileInputStream(externalFile)) {
                props.load(in);
                System.out.println("[Config] Đã nạp cấu hình từ file ngoài: " + externalFile.getAbsolutePath());
                return;
            } catch (IOException e) {
                System.err.println("[Config] Lỗi đọc file server.properties ngoài: " + e.getMessage());
            }
        }

        try (InputStream in = getClass().getClassLoader().getResourceAsStream("server.properties")) {
            if (in != null) {
                props.load(in);
                System.out.println("[Config] Đã nạp cấu hình mặc định từ resources/server.properties");
            } else {
                System.err.println("[Config] Không tìm thấy server.properties, dùng giá trị mặc định.");
            }
        } catch (IOException e) {
            System.err.println("[Config] Lỗi nạp server.properties: " + e.getMessage());
        }
    }

    public int getTcpPort() {
        return Integer.parseInt(props.getProperty("server.tcp.port", "5000").trim());
    }

    public int getUdpPort() {
        return Integer.parseInt(props.getProperty("server.udp.port", "5001").trim());
    }

    public String getServerName() {
        return props.getProperty("server.name", "Caro LAN Server").trim();
    }

    public int getThreadPoolSize() {
        return Integer.parseInt(props.getProperty("server.thread.pool.size", "50").trim());
    }

    public int getBoardSize() {
        return Integer.parseInt(props.getProperty("game.board.size", "15").trim());
    }

    public int getTurnSeconds() {
        return Integer.parseInt(props.getProperty("game.turn.seconds", "30").trim());
    }

    public String getDbUrl() {
        return props.getProperty("db.url",
                "jdbc:mysql://localhost:3306/caro_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8").trim();
    }

    public String getDbUsername() {
        return props.getProperty("db.username", "root").trim();
    }

    public String getDbPassword() {
        return props.getProperty("db.password", "123456");
    }
}
