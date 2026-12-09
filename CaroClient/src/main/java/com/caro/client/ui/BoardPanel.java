package com.caro.client.ui;

import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Component vẽ bàn cờ Caro (15x15), quân X/O sắc nét, highlight nước đi cuối và đường 5 quân chiến thắng.
 */
public class BoardPanel extends JPanel {
    private static final int CELL_SIZE = 38;
    private static final int MARGIN = 28;

    private static final Color BOARD_BG = new Color(245, 226, 188);
    private static final Color GRID_COLOR = new Color(138, 108, 72);
    private static final Color LAST_MOVE_BG = new Color(255, 236, 128, 170);
    private static final Color WIN_CELL_BG = new Color(110, 231, 130, 175);
    private static final Color X_COLOR = new Color(211, 47, 47);
    private static final Color O_COLOR = new Color(25, 118, 210);
    private static final Color WIN_LINE_COLOR = new Color(255, 152, 0);

    private int boardSize = 15;
    private char[][] board;
    private int lastRow = -1;
    private int lastCol = -1;
    private List<int[]> winningCells = new ArrayList<>();
    private boolean interactive = false;
    private BiConsumer<Integer, Integer> onCellClicked;

    public BoardPanel(int boardSize, BiConsumer<Integer, Integer> onCellClicked) {
        this.boardSize = boardSize;
        this.onCellClicked = onCellClicked;
        this.board = new char[boardSize][boardSize];

        int pixelSize = MARGIN * 2 + boardSize * CELL_SIZE;
        setPreferredSize(new Dimension(pixelSize, pixelSize));
        setMinimumSize(new Dimension(pixelSize, pixelSize));
        setBackground(BOARD_BG);

        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (!interactive || onCellClicked == null) {
                    return;
                }
                int col = (e.getX() - MARGIN) / CELL_SIZE;
                int row = (e.getY() - MARGIN) / CELL_SIZE;
                if (row >= 0 && row < BoardPanel.this.boardSize
                        && col >= 0 && col < BoardPanel.this.boardSize
                        && board[row][col] == '\0') {
                    onCellClicked.accept(row, col);
                }
            }
        });
    }

    public void resetBoard(int newSize) {
        this.boardSize = newSize;
        this.board = new char[newSize][newSize];
        this.lastRow = -1;
        this.lastCol = -1;
        this.winningCells.clear();
        int pixelSize = MARGIN * 2 + newSize * CELL_SIZE;
        setPreferredSize(new Dimension(pixelSize, pixelSize));
        revalidate();
        repaint();
    }

    public void setInteractive(boolean interactive) {
        this.interactive = interactive;
        setCursor(interactive ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
    }

    public void placePiece(int row, int col, char symbol) {
        if (row >= 0 && row < boardSize && col >= 0 && col < boardSize) {
            board[row][col] = symbol;
            lastRow = row;
            lastCol = col;
            repaint();
        }
    }

    public void setWinningCells(List<int[]> cells) {
        this.winningCells = cells != null ? new ArrayList<>(cells) : new ArrayList<>();
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int gridPixelSize = boardSize * CELL_SIZE;

        // Nền bàn cờ
        g2.setColor(BOARD_BG);
        g2.fillRect(0, 0, getWidth(), getHeight());

        // Tô màu nước đi gần nhất
        if (lastRow >= 0 && lastCol >= 0) {
            g2.setColor(LAST_MOVE_BG);
            g2.fillRect(MARGIN + lastCol * CELL_SIZE + 1, MARGIN + lastRow * CELL_SIZE + 1, CELL_SIZE - 1, CELL_SIZE - 1);
        }

        // Tô màu các ô chiến thắng
        if (!winningCells.isEmpty()) {
            g2.setColor(WIN_CELL_BG);
            for (int[] cell : winningCells) {
                g2.fillRect(MARGIN + cell[1] * CELL_SIZE + 1, MARGIN + cell[0] * CELL_SIZE + 1, CELL_SIZE - 1, CELL_SIZE - 1);
            }
        }

        // Vẽ lưới ô cờ
        g2.setColor(GRID_COLOR);
        g2.setStroke(new BasicStroke(1.2f));
        for (int i = 0; i <= boardSize; i++) {
            int offset = MARGIN + i * CELL_SIZE;
            g2.drawLine(MARGIN, offset, MARGIN + gridPixelSize, offset);
            g2.drawLine(offset, MARGIN, offset, MARGIN + gridPixelSize);
        }

        // Vẽ chỉ số hàng/cột
        g2.setColor(new Color(95, 72, 46));
        g2.setFont(new Font("SansSerif", Font.BOLD, 11));
        FontMetrics fm = g2.getFontMetrics();
        for (int i = 0; i < boardSize; i++) {
            String colLabel = String.valueOf((char) ('A' + i));
            int cx = MARGIN + i * CELL_SIZE + (CELL_SIZE - fm.stringWidth(colLabel)) / 2;
            g2.drawString(colLabel, cx, MARGIN - 8);

            String rowLabel = String.valueOf(i + 1);
            int ry = MARGIN + i * CELL_SIZE + (CELL_SIZE + fm.getAscent()) / 2 - 2;
            g2.drawString(rowLabel, MARGIN - fm.stringWidth(rowLabel) - 6, ry);
        }

        // Vẽ quân X và O
        g2.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int pad = 8;
        for (int r = 0; r < boardSize; r++) {
            for (int c = 0; c < boardSize; c++) {
                char piece = board[r][c];
                if (piece == '\0') continue;
                int x = MARGIN + c * CELL_SIZE;
                int y = MARGIN + r * CELL_SIZE;
                if (piece == 'X') {
                    g2.setColor(X_COLOR);
                    g2.drawLine(x + pad, y + pad, x + CELL_SIZE - pad, y + CELL_SIZE - pad);
                    g2.drawLine(x + CELL_SIZE - pad, y + pad, x + pad, y + CELL_SIZE - pad);
                } else if (piece == 'O') {
                    g2.setColor(O_COLOR);
                    g2.drawOval(x + pad, y + pad, CELL_SIZE - pad * 2, CELL_SIZE - pad * 2);
                }
            }
        }

        // Vẽ đường nối 5 quân chiến thắng
        if (winningCells.size() >= 2) {
            int[] first = winningCells.get(0);
            int[] last = winningCells.get(winningCells.size() - 1);
            int x1 = MARGIN + first[1] * CELL_SIZE + CELL_SIZE / 2;
            int y1 = MARGIN + first[0] * CELL_SIZE + CELL_SIZE / 2;
            int x2 = MARGIN + last[1] * CELL_SIZE + CELL_SIZE / 2;
            int y2 = MARGIN + last[0] * CELL_SIZE + CELL_SIZE / 2;
            g2.setColor(WIN_LINE_COLOR);
            g2.setStroke(new BasicStroke(4.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.drawLine(x1, y1, x2, y2);
        }

        g2.dispose();
    }
}
