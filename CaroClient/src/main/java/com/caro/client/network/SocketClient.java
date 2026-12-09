package com.caro.client.network;

import com.caro.client.protocol.MessageType;
import com.caro.client.protocol.Packet;

import javax.swing.SwingUtilities;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Lớp kết nối TCP phía Client:
 * - Luôn tách luồng đọc Socket (Listener Thread) ra khỏi luồng giao diện (Swing EDT) để không bị đơ app.
 * - Mọi callback gửi lên UI đều được bọc qua SwingUtilities.invokeLater(...).
 * - Tích hợp Heartbeat PING định kỳ để phát hiện sớm rớt mạng.
 */
public class SocketClient {
    private Socket socket;
    private BufferedReader reader;
    private PrintWriter writer;
    private final Object sendLock = new Object();

    private Thread listenerThread;
    private ScheduledExecutorService heartbeatExecutor;
    private volatile boolean connected = false;

    private final Consumer<Packet> onPacketReceived;
    private final Consumer<String> onDisconnected;

    public SocketClient(Consumer<Packet> onPacketReceived, Consumer<String> onDisconnected) {
        this.onPacketReceived = onPacketReceived;
        this.onDisconnected = onDisconnected;
    }

    public void connect(String host, int port) throws IOException {
        disconnectSilently();

        socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 5000);
        socket.setTcpNoDelay(true);

        reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        writer = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        connected = true;

        listenerThread = new Thread(this::listenLoop, "Caro-Socket-Listener");
        listenerThread.setDaemon(true);
        listenerThread.start();

        heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Caro-Heartbeat");
            t.setDaemon(true);
            return t;
        });
        heartbeatExecutor.scheduleAtFixedRate(() -> {
            if (connected) {
                sendPacket(new Packet(MessageType.PING));
            }
        }, 15, 15, TimeUnit.SECONDS);
    }

    private void listenLoop() {
        try {
            String line;
            while (connected && (line = reader.readLine()) != null) {
                if (line.trim().isEmpty()) {
                    continue;
                }
                Packet packet = Packet.fromJson(line);
                if (packet != null && !MessageType.PONG.equals(packet.getType())) {
                    SwingUtilities.invokeLater(() -> onPacketReceived.accept(packet));
                }
            }
            if (connected) {
                handleDisconnect("Server đã đóng kết nối.");
            }
        } catch (IOException e) {
            if (connected) {
                handleDisconnect("Mất kết nối tới Server: " + e.getMessage());
            }
        }
    }

    public boolean isConnected() {
        return connected && socket != null && !socket.isClosed();
    }

    public void sendPacket(Packet packet) {
        if (!isConnected() || writer == null) {
            return;
        }
        synchronized (sendLock) {
            writer.println(packet.toJson());
            writer.flush();
            if (writer.checkError()) {
                handleDisconnect("Không thể gửi dữ liệu tới Server (mất kết nối mạng).");
            }
        }
    }

    public void disconnectSilently() {
        connected = false;
        stopHeartbeat();
        closeSocket();
    }

    private void handleDisconnect(String reason) {
        if (!connected) {
            return;
        }
        connected = false;
        stopHeartbeat();
        closeSocket();
        SwingUtilities.invokeLater(() -> onDisconnected.accept(reason));
    }

    private void stopHeartbeat() {
        if (heartbeatExecutor != null) {
            heartbeatExecutor.shutdownNow();
            heartbeatExecutor = null;
        }
    }

    private void closeSocket() {
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
    }
}
