package com.caro.client.network;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tính năng mở rộng UDP Broadcast (LAN Discovery) phía Client:
 * Gửi gói tin UDP "CARO_DISCOVER" đến địa chỉ broadcast (255.255.255.255 và broadcast các card mạng)
 * để tự động phát hiện Server Cờ Caro đang chạy trong mạng LAN.
 */
public class LanDiscoveryClient {
    public static final int DEFAULT_UDP_PORT = 5001;
    private static final String DISCOVER_REQUEST = "CARO_DISCOVER";
    private static final String DISCOVER_RESPONSE_PREFIX = "CARO_SERVER|";

    public static class DiscoveredServer {
        private final String name;
        private final String host;
        private final int port;

        public DiscoveredServer(String name, String host, int port) {
            this.name = name;
            this.host = host;
            this.port = port;
        }

        public String getName() {
            return name;
        }

        public String getHost() {
            return host;
        }

        public int getPort() {
            return port;
        }

        @Override
        public String toString() {
            return name + " (" + host + ":" + port + ")";
        }
    }

    public static List<DiscoveredServer> discoverServers(int udpPort, int timeoutMs) {
        Map<String, DiscoveredServer> found = new LinkedHashMap<>();
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setBroadcast(true);
            socket.setSoTimeout(timeoutMs);

            byte[] reqBytes = DISCOVER_REQUEST.getBytes(StandardCharsets.UTF_8);

            // Gửi tới 255.255.255.255
            try {
                socket.send(new DatagramPacket(reqBytes, reqBytes.length,
                        InetAddress.getByName("255.255.255.255"), udpPort));
            } catch (IOException ignored) {
            }

            // Gửi tới địa chỉ broadcast của từng card mạng đang hoạt động
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface iface = interfaces.nextElement();
                if (iface.isLoopback() || !iface.isUp()) continue;
                for (InterfaceAddress ia : iface.getInterfaceAddresses()) {
                    InetAddress broadcast = ia.getBroadcast();
                    if (broadcast != null) {
                        try {
                            socket.send(new DatagramPacket(reqBytes, reqBytes.length, broadcast, udpPort));
                        } catch (IOException ignored) {
                        }
                    }
                }
            }

            long deadline = System.currentTimeMillis() + timeoutMs;
            byte[] buf = new byte[256];
            while (System.currentTimeMillis() < deadline) {
                int remaining = (int) Math.max(100, deadline - System.currentTimeMillis());
                socket.setSoTimeout(remaining);
                DatagramPacket resp = new DatagramPacket(buf, buf.length);
                try {
                    socket.receive(resp);
                    String text = new String(resp.getData(), 0, resp.getLength(), StandardCharsets.UTF_8).trim();
                    if (text.startsWith(DISCOVER_RESPONSE_PREFIX)) {
                        String[] parts = text.split("\\|");
                        if (parts.length >= 3) {
                            String name = parts[1];
                            int tcpPort = Integer.parseInt(parts[2]);
                            String host = resp.getAddress().getHostAddress();
                            String key = host + ":" + tcpPort;
                            found.putIfAbsent(key, new DiscoveredServer(name, host, tcpPort));
                        }
                    }
                } catch (SocketTimeoutException e) {
                    break;
                } catch (NumberFormatException ignored) {
                }
            }
        } catch (IOException ignored) {
        }
        return new ArrayList<>(found.values());
    }
}
