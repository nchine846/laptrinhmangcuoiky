package com.caro.client.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * Màn hình Sảnh chờ (Lobby):
 * - Thông tin cá nhân (Username, Elo, Thắng/Thua/Hòa) & số người online.
 * - Danh sách phòng chơi (Tạo phòng tùy chỉnh, Vào phòng, Xem trận đấu/Theo dõi, Ghép trận nhanh, Làm mới).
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
        setSize(1060, 580);
        setLocationRelativeTo(null);

        roomModel = new DefaultTableModel(
                new Object[]{"Mã phòng", "Tên phòng", "Chủ phòng", "Bàn cờ", "Thời gian", "Luật chơi", "Cược Elo", "Người chơi", "Khán giả", "Mật khẩu", "Trạng thái"}, 0) {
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
                    int row = roomTable.getSelectedRow();
                    if (row >= 0) {
                        String status = String.valueOf(roomModel.getValueAt(row, 10));
                        if ("Đang đấu".equals(status)) {
                            spectateSelectedRoom();
                        } else {
                            joinSelectedRoom();
                        }
                    }
                }
            }
        });

        panel.add(new JScrollPane(roomTable), BorderLayout.CENTER);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        JButton createBtn = new JButton("Tạo phòng tùy chỉnh");
        JButton joinBtn = new JButton("Vào chơi");
        JButton spectateBtn = new JButton("Xem trận đấu");
        JButton quickBtn = new JButton("Ghép trận nhanh");
        JButton refreshBtn = new JButton("Làm mới");

        createBtn.setBackground(new Color(25, 118, 210));
        createBtn.setForeground(Color.WHITE);
        spectateBtn.setBackground(new Color(123, 31, 162));
        spectateBtn.setForeground(Color.WHITE);
        quickBtn.setBackground(new Color(46, 125, 50));
        quickBtn.setForeground(Color.WHITE);

        createBtn.addActionListener(e -> showCustomRoomDialog());
        joinBtn.addActionListener(e -> joinSelectedRoom());
        spectateBtn.addActionListener(e -> spectateSelectedRoom());
        quickBtn.addActionListener(e -> controller.quickMatch());
        refreshBtn.addActionListener(e -> controller.requestRoomList());

        controls.add(createBtn);
        controls.add(joinBtn);
        controls.add(spectateBtn);
        controls.add(quickBtn);
        controls.add(refreshBtn);
        panel.add(controls, BorderLayout.SOUTH);

        return panel;
    }

    /**
     * Hộp thoại Tạo phòng tùy chỉnh (Tên phòng, Kích thước bàn cờ, Thời gian lượt, Luật chơi, Mức cược Elo, Mật khẩu).
     */
    private void showCustomRoomDialog() {
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JTextField nameField = new JTextField(18);
        JComboBox<String> sizeBox = new JComboBox<>(new String[]{"15x15 (Tiêu chuẩn)", "20x20 (Bàn lớn)"});
        JComboBox<String> timerBox = new JComboBox<>(new String[]{"15 giây / lượt", "30 giây / lượt", "45 giây / lượt", "60 giây / lượt"});
        timerBox.setSelectedIndex(1); // Mặc định 30s
        JComboBox<String> ruleBox = new JComboBox<>(new String[]{
                "Tự do (Đủ 5 quân là thắng)",
                "Caro Việt Nam (Chặn 2 đầu không thắng)"
        });
        JComboBox<String> betBox = new JComboBox<>(new String[]{
                "0 - Tính Elo chuẩn",
                "25 Elo",
                "50 Elo",
                "100 Elo",
                "200 Elo"
        });
        JPasswordField passwordField = new JPasswordField(18);

        gbc.gridx = 0; gbc.gridy = 0; form.add(new JLabel("Tên phòng:"), gbc);
        gbc.gridx = 1; gbc.gridy = 0; form.add(nameField, gbc);

        gbc.gridx = 0; gbc.gridy = 1; form.add(new JLabel("Kích thước bàn cờ:"), gbc);
        gbc.gridx = 1; gbc.gridy = 1; form.add(sizeBox, gbc);

        gbc.gridx = 0; gbc.gridy = 2; form.add(new JLabel("Thời gian mỗi lượt:"), gbc);
        gbc.gridx = 1; gbc.gridy = 2; form.add(timerBox, gbc);

        gbc.gridx = 0; gbc.gridy = 3; form.add(new JLabel("Luật chơi:"), gbc);
        gbc.gridx = 1; gbc.gridy = 3; form.add(ruleBox, gbc);

        gbc.gridx = 0; gbc.gridy = 4; form.add(new JLabel("Mức cược (Elo):"), gbc);
        gbc.gridx = 1; gbc.gridy = 4; form.add(betBox, gbc);

        gbc.gridx = 0; gbc.gridy = 5; form.add(new JLabel("Mật khẩu (tùy chọn):"), gbc);
        gbc.gridx = 1; gbc.gridy = 5; form.add(passwordField, gbc);

        gbc.gridx = 0; gbc.gridy = 6; gbc.gridwidth = 2;
        JLabel hint = new JLabel("Để trống mật khẩu nếu muốn tạo phòng công khai. Cược > 0 yêu cầu cả 2 đủ Elo.");
        hint.setFont(new Font("SansSerif", Font.ITALIC, 11));
        hint.setForeground(Color.GRAY);
        form.add(hint, gbc);

        int result = JOptionPane.showConfirmDialog(this, form, "Tạo phòng chơi tùy chỉnh",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result == JOptionPane.OK_OPTION) {
            String roomName = nameField.getText().trim();
            int boardSize = (sizeBox.getSelectedIndex() == 1) ? 20 : 15;
            int[] timerValues = {15, 30, 45, 60};
            int turnSeconds = timerValues[timerBox.getSelectedIndex()];
            String gameRule = (ruleBox.getSelectedIndex() == 1) ? "BLOCK_TWO_ENDS" : "FREE_STYLE";
            int[] betValues = {0, 25, 50, 100, 200};
            int eloBet = betValues[betBox.getSelectedIndex()];
            String password = new String(passwordField.getPassword()).trim();
            controller.createRoom(roomName, boardSize, turnSeconds, gameRule, eloBet, password);
        }
    }

    private String promptPasswordIfNeeded(int selectedRow) {
        String lockText = String.valueOf(roomModel.getValueAt(selectedRow, 9));
        if (!"Có khóa".equals(lockText)) {
            return "";
        }
        JPasswordField pf = new JPasswordField(16);
        int ok = JOptionPane.showConfirmDialog(this, pf, "Phòng có mật khẩu — Nhập mật khẩu:",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (ok != JOptionPane.OK_OPTION) {
            return null;
        }
        return new String(pf.getPassword());
    }

    private void joinSelectedRoom() {
        int selected = roomTable.getSelectedRow();
        if (selected < 0) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn một phòng trong danh sách.", "Thông báo", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String password = promptPasswordIfNeeded(selected);
        if (password == null) {
            return;
        }
        String roomId = String.valueOf(roomModel.getValueAt(selected, 0));
        controller.joinRoom(roomId, password);
    }

    private void spectateSelectedRoom() {
        int selected = roomTable.getSelectedRow();
        if (selected < 0) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn một phòng để theo dõi.", "Thông báo", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String password = promptPasswordIfNeeded(selected);
        if (password == null) {
            return;
        }
        String roomId = String.valueOf(roomModel.getValueAt(selected, 0));
        controller.spectateRoom(roomId, password);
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
            int boardSize = obj.has("boardSize") ? obj.get("boardSize").getAsInt() : 15;
            int turnSeconds = obj.has("turnSeconds") ? obj.get("turnSeconds").getAsInt() : 30;
            String gameRule = (obj.has("gameRule") && "BLOCK_TWO_ENDS".equals(obj.get("gameRule").getAsString()))
                    ? "Chặn 2 đầu" : "Tự do";
            int eloBet = obj.has("eloBet") ? obj.get("eloBet").getAsInt() : 0;
            String eloBetText = (eloBet > 0) ? (eloBet + " Elo") : "Chuẩn";
            int specCount = obj.has("spectatorCount") ? obj.get("spectatorCount").getAsInt() : 0;
            boolean hasPwd = obj.has("hasPassword") && obj.get("hasPassword").getAsBoolean();

            roomModel.addRow(new Object[]{
                    obj.get("roomId").getAsString(),
                    obj.get("roomName").getAsString(),
                    obj.get("hostName").getAsString(),
                    boardSize + "x" + boardSize,
                    turnSeconds + "s",
                    gameRule,
                    eloBetText,
                    obj.get("playerCount").getAsInt() + "/" + obj.get("maxPlayers").getAsInt(),
                    specCount,
                    hasPwd ? "Có khóa" : "Công khai",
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
