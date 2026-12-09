package com.caro.server.network;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;

/**
 * Dịch vụ mở rộng UDP Broadcast (LAN Discovery):
 * Lắng nghe gói tin UDP "CARO_DISCOVER" từ các máy Client trong cùng mạng LAN
 * và phản hồi lại tên Server + cổng TCP để Client tự động điền địa chỉ kết nối.
 */
public class LanDiscoveryServer implements Runnable {
    public static final String DISCOVER_REQUEST = "CARO_DISCOVER";
    public static final String DISCOVER_RESPONSE_PREFIX = "CARO_SERVER|";

    private final int udpPort;
    private final int tcpPort;
    private final String serverName;
    private DatagramSocket socket;
    private volatile boolean running = true;

    public LanDiscoveryServer(int udpPort, int tcpPort, String serverName) {
        this.udpPort = udpPort;
        this.tcpPort = tcpPort;
        this.serverName = serverName;
    }

    @Override
    public void run() {
        try {
            socket = new DatagramSocket(udpPort);
            socket.setBroadcast(true);
            System.out.println("[UDP Discovery] Đang lắng nghe quét LAN trên cổng UDP " + udpPort);

            byte[] buffer = new byte[256];
            while (running) {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);

                String msg = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8).trim();
                if (DISCOVER_REQUEST.equals(msg)) {
                    String responseText = DISCOVER_RESPONSE_PREFIX + serverName + "|" + tcpPort;
                    byte[] respBytes = responseText.getBytes(StandardCharsets.UTF_8);
                    DatagramPacket response = new DatagramPacket(
                            respBytes, respBytes.length, packet.getAddress(), packet.getPort());
                    socket.send(response);
                }
            }
        } catch (SocketException e) {
            if (running) {
                System.err.println("[UDP Discovery] Lỗi socket UDP: " + e.getMessage());
            }
        } catch (IOException e) {
            if (running) {
                System.err.println("[UDP Discovery] Lỗi I/O UDP: " + e.getMessage());
            }
        }
    }

    public void stop() {
        running = false;
        if (socket != null && !socket.isClosed()) {
            socket.close();
        }
    }
}
