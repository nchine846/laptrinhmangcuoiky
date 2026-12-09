package com.caro.client.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * Màn hình Sảnh chờ (Lobby):
 * - Thông tin cá nhân (Username, Elo, Thắng/Thua/Hòa) & số người online.
 * - Danh sách phòng chơi (Tạo phòng, Vào phòng, Ghép trận nhanh, Làm mới).
 * - Bảng xếp hạng Top Elo & Lịch sử trận đấu.
 */
public class LobbyFrame extends JFrame {
    private final ClientController controller;

    private final JLabel profileLabel = new JLabel("Người chơi: ...");
    private final JLabel onlineLabel = new JLabel("Online: 1");

    private final DefaultTableModel roomModel;
    private final JTable roomTable;

    private final DefaultTableModel leaderboardModel;
    private final DefaultTableModel historyModel;

    public LobbyFrame(ClientController controller) {
        this.controller = controller;
        setTitle("Cờ Caro Online - Sảnh chờ (Lobby)");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(820, 560);
        setLocationRelativeTo(null);

        roomModel = new DefaultTableModel(
                new Object[]{"Mã phòng", "Tên phòng", "Chủ phòng", "Sĩ số", "Trạng thái"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        roomTable = new JTable(roomModel);
        roomTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        roomTable.setRowHeight(26);

        leaderboardModel = new DefaultTableModel(
                new Object[]{"Hạng", "Người chơi", "Elo", "Thắng", "Thua", "Hòa"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        historyModel = new DefaultTableModel(
                new Object[]{"Mã trận", "Quân X", "Quân O", "Người thắng", "Kết thúc", "Thời gian"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        initUI();
    }

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        // Header: thông tin cá nhân + đăng xuất
        JPanel topBar = new JPanel(new BorderLayout(10, 0));
        topBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(210, 210, 210)),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        topBar.setBackground(new Color(245, 248, 252));

        profileLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
        profileLabel.setForeground(new Color(25, 118, 210));
        onlineLabel.setFont(new Font("SansSerif", Font.PLAIN, 13));
        onlineLabel.setForeground(new Color(46, 125, 50));

        JButton logoutBtn = new JButton("Đăng xuất");
        logoutBtn.addActionListener(e -> controller.logout());

        JPanel rightTop = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        rightTop.setOpaque(false);
        rightTop.add(onlineLabel);
        rightTop.add(logoutBtn);

        topBar.add(profileLabel, BorderLayout.WEST);
        topBar.add(rightTop, BorderLayout.EAST);
        root.add(topBar, BorderLayout.NORTH);

        // Tabs: Phòng chơi | Bảng xếp hạng | Lịch sử đấu
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Danh sách phòng", buildRoomsTab());
        tabs.addTab("Bảng xếp hạng (Top Elo)", buildLeaderboardTab());
        tabs.addTab("Lịch sử đấu", buildHistoryTab());

        tabs.addChangeListener(e -> {
            int idx = tabs.getSelectedIndex();
            if (idx == 0) {
                controller.requestRoomList();
            } else if (idx == 1) {
                controller.requestLeaderboard();
            } else if (idx == 2) {
                controller.requestMatchHistory();
            }
        });

        root.add(tabs, BorderLayout.CENTER);
        setContentPane(root);
    }

    private JPanel buildRoomsTab() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(8, 4, 4, 4));

        roomTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    joinSelectedRoom();
                }
            }
        });

        panel.add(new JScrollPane(roomTable), BorderLayout.CENTER);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        JButton createBtn = new JButton("Tạo phòng mới");
        JButton joinBtn = new JButton("Vào phòng đã chọn");
        JButton quickBtn = new JButton("Ghép trận nhanh");
        JButton refreshBtn = new JButton("Làm mới");

        quickBtn.setBackground(new Color(46, 125, 50));
        quickBtn.setForeground(Color.WHITE);
        createBtn.setBackground(new Color(25, 118, 210));
        createBtn.setForeground(Color.WHITE);

        createBtn.addActionListener(e -> {
            String roomName = JOptionPane.showInputDialog(this, "Nhập tên phòng chơi:", "Tạo phòng mới", JOptionPane.PLAIN_MESSAGE);
            if (roomName != null) {
                controller.createRoom(roomName.trim());
            }
        });
        joinBtn.addActionListener(e -> joinSelectedRoom());
        quickBtn.addActionListener(e -> controller.quickMatch());
        refreshBtn.addActionListener(e -> controller.requestRoomList());

        controls.add(createBtn);
        controls.add(joinBtn);
        controls.add(quickBtn);
        controls.add(refreshBtn);
        panel.add(controls, BorderLayout.SOUTH);

        return panel;
    }

    private JPanel buildLeaderboardTab() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(8, 4, 4, 4));
        JTable table = new JTable(leaderboardModel);
        table.setRowHeight(24);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);

        JButton refreshBtn = new JButton("Tải lại bảng xếp hạng");
        refreshBtn.addActionListener(e -> controller.requestLeaderboard());
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        bottom.add(refreshBtn);
        panel.add(bottom, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildHistoryTab() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(8, 4, 4, 4));
        JTable table = new JTable(historyModel);
        table.setRowHeight(24);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);

        JButton refreshBtn = new JButton("Tải lại lịch sử đấu");
        refreshBtn.addActionListener(e -> controller.requestMatchHistory());
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        bottom.add(refreshBtn);
        panel.add(bottom, BorderLayout.SOUTH);
        return panel;
    }

    private void joinSelectedRoom() {
        int selected = roomTable.getSelectedRow();
        if (selected < 0) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn một phòng trong danh sách.", "Thông báo", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String roomId = String.valueOf(roomModel.getValueAt(selected, 0));
        controller.joinRoom(roomId);
    }

    public void updateProfile(String username, int elo, int wins, int losses, int draws) {
        profileLabel.setText(String.format("Người chơi: %s  |  Elo: %d  |  Thắng: %d  -  Thua: %d  -  Hòa: %d",
                username, elo, wins, losses, draws));
    }

    public void updateRoomList(JsonArray rooms, int onlineCount) {
        onlineLabel.setText("Đang online: " + onlineCount);
        roomModel.setRowCount(0);
        if (rooms == null) return;
        for (JsonElement el : rooms) {
            JsonObject obj = el.getAsJsonObject();
            String status = "PLAYING".equals(obj.get("status").getAsString()) ? "Đang đấu" : "Đang chờ";
            roomModel.addRow(new Object[]{
                    obj.get("roomId").getAsString(),
                    obj.get("roomName").getAsString(),
                    obj.get("hostName").getAsString(),
                    obj.get("playerCount").getAsInt() + "/" + obj.get("maxPlayers").getAsInt(),
                    status
            });
        }
    }

    public void updateLeaderboard(JsonArray players) {
        leaderboardModel.setRowCount(0);
        if (players == null) return;
        int rank = 1;
        for (JsonElement el : players) {
            JsonObject obj = el.getAsJsonObject();
            leaderboardModel.addRow(new Object[]{
                    rank++,
                    obj.get("username").getAsString(),
                    obj.get("elo").getAsInt(),
                    obj.get("wins").getAsInt(),
                    obj.get("losses").getAsInt(),
                    obj.get("draws").getAsInt()
            });
        }
    }

    public void updateHistory(JsonArray matches) {
        historyModel.setRowCount(0);
        if (matches == null) return;
        for (JsonElement el : matches) {
            JsonObject obj = el.getAsJsonObject();
            historyModel.addRow(new Object[]{
                    obj.get("id").getAsInt(),
                    obj.get("playerX").getAsString(),
                    obj.get("playerO").getAsString(),
                    obj.get("winner").getAsString(),
                    translateResultType(obj.get("resultType").getAsString()),
                    obj.get("playedAt").getAsString()
            });
        }
    }

    private String translateResultType(String type) {
        switch (type) {
            case "FIVE_IN_A_ROW": return "5 quân liên tiếp";
            case "TIMEOUT": return "Hết giờ";
            case "SURRENDER": return "Đầu hàng";
            case "DISCONNECT": return "Mất kết nối";
            case "LEAVE": return "Rời phòng";
            case "DRAW": return "Hòa";
            default: return type;
        }
    }
}
