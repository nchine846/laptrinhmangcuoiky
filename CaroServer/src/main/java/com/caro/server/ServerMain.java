package com.caro.server;

import com.caro.server.config.ServerConfig;
import com.caro.server.dao.DatabaseConnection;
import com.caro.server.dao.MatchDAO;
import com.caro.server.dao.UserDAO;
import com.caro.server.network.CaroServer;
import com.caro.server.service.AuthService;
import com.caro.server.service.RoomManager;

/**
 * Điểm khởi chạy chính của CaroServer (Kiến trúc 3-Layer: Network -> Service -> DAO).
 */
public class ServerMain {
    public static void main(String[] args) {
        ServerConfig config = new ServerConfig();

        // Layer 3: DAO (MySQL qua JDBC - quản trị bằng MySQL Workbench)
        DatabaseConnection db = new DatabaseConnection(config);
        if (!db.testConnection()) {
            System.err.println("[ServerMain] Dừng khởi động do chưa kết nối được tới MySQL.");
            System.exit(1);
        }
        System.out.println("[DB] Kết nối MySQL thành công!");

        UserDAO userDAO = new UserDAO(db);
        MatchDAO matchDAO = new MatchDAO(db);

        // Layer 2: Service / GameLogic
        AuthService authService = new AuthService(userDAO);
        RoomManager roomManager = new RoomManager(
                config.getBoardSize(),
                config.getTurnSeconds(),
                userDAO,
                matchDAO,
                authService
        );

        // Layer 1: Network / Handler
        CaroServer server = new CaroServer(config, authService, roomManager, userDAO, matchDAO);

        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "Server-Shutdown-Hook"));

        try {
            server.start();
        } catch (Exception e) {
            System.err.println("[ServerMain] Lỗi nghiêm trọng khi chạy Server: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
