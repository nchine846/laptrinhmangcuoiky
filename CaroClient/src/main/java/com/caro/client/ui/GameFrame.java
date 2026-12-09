package com.caro.client.ui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;

/**
 * Màn hình Bàn cờ (Game Board):
 * - Bàn cờ Caro 15x15 với highlight nước đi mới nhất & đường 5 ô chiến thắng.
 * - Đồng hồ đếm ngược 30 giây/lượt.
 * - Khung chat thời gian thực.
 * - Các nút: Đầu hàng, Xin chơi lại, Rời phòng.
 */
public class GameFrame extends JFrame {
    private final ClientController controller;

    private final BoardPanel boardPanel;
    private final JLabel roomTitleLabel = new JLabel("Phòng chơi", SwingConstants.LEFT);
    private final JLabel playersLabel = new JLabel("Đang chờ đối thủ...", SwingConstants.LEFT);
    private final JLabel turnLabel = new JLabel("TRẠNG THÁI: ĐANG CHỜ", SwingConstants.CENTER);
    private final JLabel timerLabel = new JLabel("30s", SwingConstants.CENTER);

    private final JTextArea chatArea = new JTextArea();
    private final JTextField chatInput = new JTextField();
    private final JButton sendChatBtn = new JButton("Gửi");

    private final JButton surrenderBtn = new JButton("Đầu hàng");
    private final JButton rematchBtn = new JButton("Xin chơi lại");
    private final JButton leaveBtn = new JButton("Rời phòng");

    private String yourSymbol = "";
    private String currentTurn = "";
    private boolean playing = false;

    public GameFrame(ClientController controller) {
        this.controller = controller;
        setTitle("Cờ Caro Online - Bàn cờ");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);

        boardPanel = new BoardPanel(15, this::onBoardCellClicked);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                confirmAndLeave();
            }
        });

        initUI();
        pack();
        setLocationRelativeTo(null);
    }

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout(12, 10));
        root.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

        // Thanh thông tin phía trên
        JPanel topPanel = new JPanel(new BorderLayout(10, 4));
        topPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(210, 210, 210)),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        topPanel.setBackground(new Color(248, 250, 253));

        JPanel infoLeft = new JPanel(new GridLayout(2, 1, 2, 2));
        infoLeft.setOpaque(false);
        roomTitleLabel.setFont(new Font("SansSerif", Font.BOLD, 15));
        playersLabel.setFont(new Font("SansSerif", Font.PLAIN, 13));
        infoLeft.add(roomTitleLabel);
        infoLeft.add(playersLabel);

        turnLabel.setFont(new Font("SansSerif", Font.BOLD, 15));
        turnLabel.setOpaque(true);
        turnLabel.setBackground(new Color(227, 242, 253));
        turnLabel.setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 14));

        timerLabel.setFont(new Font("SansSerif", Font.BOLD, 22));
        timerLabel.setPreferredSize(new Dimension(76, 40));
        timerLabel.setOpaque(true);
        timerLabel.setBackground(new Color(232, 245, 233));
        timerLabel.setForeground(new Color(46, 125, 50));
        timerLabel.setBorder(BorderFactory.createLineBorder(new Color(165, 214, 167)));

        topPanel.add(infoLeft, BorderLayout.WEST);
        topPanel.add(turnLabel, BorderLayout.CENTER);
        topPanel.add(timerLabel, BorderLayout.EAST);

        root.add(topPanel, BorderLayout.NORTH);

        // Bàn cờ ở giữa
        JPanel boardWrapper = new JPanel(new BorderLayout());
        boardWrapper.setBorder(BorderFactory.createLineBorder(new Color(180, 150, 110), 2));
        boardWrapper.add(boardPanel, BorderLayout.CENTER);
        root.add(boardWrapper, BorderLayout.CENTER);

        // Cột bên phải: Chat + Nút điều khiển
        JPanel rightPanel = new JPanel(new BorderLayout(8, 8));
        rightPanel.setPreferredSize(new Dimension(280, 560));

        JLabel chatHeader = new JLabel("Chat trong phòng");
        chatHeader.setFont(new Font("SansSerif", Font.BOLD, 13));

        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatArea.setFont(new Font("SansSerif", Font.PLAIN, 13));

        JPanel chatInputPanel = new JPanel(new BorderLayout(5, 0));
        chatInputPanel.add(chatInput, BorderLayout.CENTER);
        chatInputPanel.add(sendChatBtn, BorderLayout.EAST);

        JPanel chatBox = new JPanel(new BorderLayout(5, 5));
        chatBox.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(210, 210, 210)),
                BorderFactory.createEmptyBorder(6, 6, 6, 6)));
        chatBox.add(chatHeader, BorderLayout.NORTH);
        chatBox.add(new JScrollPane(chatArea), BorderLayout.CENTER);
        chatBox.add(chatInputPanel, BorderLayout.SOUTH);

        JPanel actionPanel = new JPanel(new GridLayout(3, 1, 6, 6));
        surrenderBtn.setBackground(new Color(229, 57, 53));
        surrenderBtn.setForeground(Color.WHITE);
        rematchBtn.setBackground(new Color(46, 125, 50));
        rematchBtn.setForeground(Color.WHITE);

        actionPanel.add(surrenderBtn);
        actionPanel.add(rematchBtn);
        actionPanel.add(leaveBtn);

        rightPanel.add(chatBox, BorderLayout.CENTER);
        rightPanel.add(actionPanel, BorderLayout.SOUTH);
        root.add(rightPanel, BorderLayout.EAST);

        setContentPane(root);

        // Sự kiện Chat & Nút
        sendChatBtn.addActionListener(e -> sendChat());
        chatInput.addActionListener(e -> sendChat());

        surrenderBtn.addActionListener(e -> {
            if (!playing) return;
            int confirm = JOptionPane.showConfirmDialog(this,
                    "Bạn có chắc chắn muốn đầu hàng ván này?",
                    "Xác nhận đầu hàng",
                    JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) {
                controller.sendSurrender();
            }
        });

        rematchBtn.addActionListener(e -> {
            rematchBtn.setEnabled(false);
            appendChat("Hệ thống", "Đã gửi lời mời chơi lại tới đối thủ...");
            controller.sendRematchRequest();
        });

        leaveBtn.addActionListener(e -> confirmAndLeave());
    }

    private void onBoardCellClicked(int row, int col) {
        if (playing && yourSymbol.equals(currentTurn)) {
            // Khóa tạm thời trong khi chờ Server xác nhận nước đi
            boardPanel.setInteractive(false);
            controller.sendMove(row, col);
        }
    }

    private void sendChat() {
        String text = chatInput.getText().trim();
        if (!text.isEmpty()) {
            controller.sendChat(text);
            chatInput.setText("");
        }
    }

    private void confirmAndLeave() {
        if (playing) {
            int confirm = JOptionPane.showConfirmDialog(this,
                    "Ván đấu đang diễn ra! Rời phòng ngay bây giờ bạn sẽ bị xử THUA.\nBạn vẫn muốn rời phòng?",
                    "Xác nhận rời phòng",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE);
            if (confirm != JOptionPane.YES_OPTION) {
                return;
            }
        }
        controller.leaveRoom();
    }

    public void enterWaitingRoom(String roomId, String roomName) {
        this.playing = false;
        this.yourSymbol = "X";
        this.currentTurn = "";
        boardPanel.resetBoard(15);
        boardPanel.setInteractive(false);
        chatArea.setText("");

        roomTitleLabel.setText("Phòng [" + roomId + "] - " + roomName);
        playersLabel.setText("Bạn là chủ phòng (Quân X) — Đang chờ đối thủ vào phòng...");
        turnLabel.setText("ĐANG CHỜ ĐỐI THỦ...");
        turnLabel.setBackground(new Color(255, 248, 225));
        turnLabel.setForeground(new Color(141, 110, 99));
        timerLabel.setText("--");

        surrenderBtn.setEnabled(false);
        rematchBtn.setEnabled(false);
        appendChat("Hệ thống", "Đã tạo phòng " + roomId + ". Hãy chờ đối thủ tham gia!");
    }

    public void startGame(String roomId, String roomName, int boardSize, int turnSeconds,
                          String yourSymbol, String currentTurn,
                          String playerX, int playerXElo, String playerO, int playerOElo) {
        this.yourSymbol = yourSymbol;
        this.currentTurn = currentTurn;
        this.playing = true;

        boardPanel.resetBoard(boardSize);
        roomTitleLabel.setText("Phòng [" + roomId + "] - " + roomName + "  (Bạn cầm quân " + yourSymbol + ")");
        playersLabel.setText(String.format("X: %s (Elo %d)   vs   O: %s (Elo %d)",
                playerX, playerXElo, playerO, playerOElo));

        surrenderBtn.setEnabled(true);
        rematchBtn.setEnabled(false);

        updateTurnState(currentTurn);
        updateTimer(turnSeconds);
        appendChat("Hệ thống", "Trận đấu bắt đầu! " + playerX + " (X) đi trước.");
    }

    public void applyMove(int row, int col, String symbol, String nextTurn) {
        if (symbol != null && !symbol.isEmpty()) {
            boardPanel.placePiece(row, col, symbol.charAt(0));
        }
        if (nextTurn != null && !nextTurn.isEmpty()) {
            updateTurnState(nextTurn);
        }
    }

    public void restoreTurnInteractiveIfNeeded() {
        if (playing && yourSymbol.equals(currentTurn)) {
            boardPanel.setInteractive(true);
        }
    }

    private void updateTurnState(String turn) {
        this.currentTurn = turn;
        boolean myTurn = playing && yourSymbol.equals(turn);
        boardPanel.setInteractive(myTurn);
        if (myTurn) {
            turnLabel.setText("TỚI LƯỢT BẠN (" + yourSymbol + ")");
            turnLabel.setBackground(new Color(200, 230, 201));
            turnLabel.setForeground(new Color(27, 94, 32));
        } else {
            turnLabel.setText("LƯỢT ĐỐI THỦ (" + turn + ")");
            turnLabel.setBackground(new Color(255, 224, 178));
            turnLabel.setForeground(new Color(230, 81, 0));
        }
    }

    public void updateTimer(int seconds) {
        timerLabel.setText(seconds + "s");
        if (seconds <= 10) {
            timerLabel.setBackground(new Color(255, 205, 210));
            timerLabel.setForeground(new Color(198, 40, 40));
        } else {
            timerLabel.setBackground(new Color(232, 245, 233));
            timerLabel.setForeground(new Color(46, 125, 50));
        }
    }

    public void onGameOver(boolean draw, String winner, String reason, List<int[]> winningCells,
                           String eloSummary) {
        this.playing = false;
        boardPanel.setInteractive(false);
        boardPanel.setWinningCells(winningCells);
        surrenderBtn.setEnabled(false);
        rematchBtn.setEnabled(true);

        if (draw) {
            turnLabel.setText("KẾT QUẢ: HÒA!");
            turnLabel.setBackground(new Color(224, 224, 224));
            turnLabel.setForeground(Color.DARK_GRAY);
        } else {
            turnLabel.setText("CHIẾN THẮNG: " + winner);
            turnLabel.setBackground(new Color(255, 245, 157));
            turnLabel.setForeground(new Color(191, 54, 12));
        }

        appendChat("Hệ thống", reason + (eloSummary != null && !eloSummary.isEmpty() ? " | " + eloSummary : ""));
        JOptionPane.showMessageDialog(this,
                reason + (eloSummary != null && !eloSummary.isEmpty() ? "\n" + eloSummary : ""),
                "Kết thúc ván đấu",
                JOptionPane.INFORMATION_MESSAGE);
    }

    public void enableRematchButton() {
        if (!playing) {
            rematchBtn.setEnabled(true);
        }
    }

    public void appendChat(String sender, String message) {
        chatArea.append("[" + sender + "]: " + message + "\n");
        chatArea.setCaretPosition(chatArea.getDocument().getLength());
    }
}
