package com.caro.server.network;

import com.caro.server.config.ServerConfig;
import com.caro.server.dao.MatchDAO;
import com.caro.server.dao.UserDAO;
import com.caro.server.service.AuthService;
import com.caro.server.service.RoomManager;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.Enumeration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Tầng Network - Server TCP chính, mở cổng lắng nghe, cấp phát ThreadPool cho từng ClientHandler
 * và khởi chạy song song dịch vụ UDP LAN Discovery.
 */
public class CaroServer {
    private final ServerConfig config;
    private final AuthService authService;
    private final RoomManager roomManager;
    private final UserDAO userDAO;
    private final MatchDAO matchDAO;
    private final ExecutorService clientPool;

    private ServerSocket serverSocket;
    private LanDiscoveryServer lanDiscoveryServer;
    private volatile boolean running = true;

    public CaroServer(ServerConfig config, AuthService authService, RoomManager roomManager,
                      UserDAO userDAO, MatchDAO matchDAO) {
        this.config = config;
        this.authService = authService;
        this.roomManager = roomManager;
        this.userDAO = userDAO;
        this.matchDAO = matchDAO;
        this.clientPool = Executors.newFixedThreadPool(config.getThreadPoolSize());
    }

    public void start() throws IOException {
        // Khởi chạy UDP LAN Discovery trên luồng daemon riêng
        lanDiscoveryServer = new LanDiscoveryServer(config.getUdpPort(), config.getTcpPort(), config.getServerName());
        Thread udpThread = new Thread(lanDiscoveryServer, "UDP-LAN-Discovery");
        udpThread.setDaemon(true);
        udpThread.start();

        serverSocket = new ServerSocket(config.getTcpPort());
        System.out.println("=======================================================");
        System.out.println("  CARO GAME SERVER ĐÃ KHỞI ĐỘNG THÀNH CÔNG!");
        System.out.println("  - TCP Port : " + config.getTcpPort());
        System.out.println("  - UDP Port : " + config.getUdpPort() + " (LAN Auto-Discovery)");
        System.out.println("  - Bàn cờ   : " + config.getBoardSize() + "x" + config.getBoardSize()
                + " | Thời gian/lượt: " + config.getTurnSeconds() + "s");
        printLocalIpAddresses();
        System.out.println("=======================================================");

        while (running) {
            try {
                Socket clientSocket = serverSocket.accept();
                clientSocket.setTcpNoDelay(true);
                ClientHandler handler = new ClientHandler(clientSocket, authService, roomManager, userDAO, matchDAO);
                clientPool.submit(handler);
            } catch (SocketException e) {
                if (running) {
                    System.err.println("[Server] Lỗi chấp nhận kết nối: " + e.getMessage());
                }
            }
        }
    }

    public void stop() {
        running = false;
        if (lanDiscoveryServer != null) {
            lanDiscoveryServer.stop();
        }
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
        }
        roomManager.shutdown();
        clientPool.shutdownNow();
        System.out.println("[Server] Đã dừng Caro Game Server.");
    }

    private void printLocalIpAddresses() {
        System.out.println("  - Địa chỉ IP mạng LAN (để các máy Client khác kết nối):");
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces.hasMoreElements()) {
                NetworkInterface iface = ifaces.nextElement();
                if (!iface.isUp() || iface.isLoopback()) continue;
                Enumeration<InetAddress> addrs = iface.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address) {
                        System.out.println("      * " + addr.getHostAddress() + " (" + iface.getDisplayName() + ")");
                    }
                }
            }
        } catch (SocketException ignored) {
        }
    }
}
