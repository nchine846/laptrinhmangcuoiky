package com.caro.server.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Tầng Service / GameLogic - Quản lý trạng thái bàn cờ Caro trên Server (Authoritative Server).
 * Kiểm tra tính hợp lệ nước đi, phát hiện 5 quân liên tiếp (ngang/dọc/chéo) và hòa.
 */
public class GameEngine {
    public static final char EMPTY = '\0';
    public static final char SYMBOL_X = 'X';
    public static final char SYMBOL_O = 'O';
    public static final int WIN_LENGTH = 5;

    private final int size;
    private final char[][] board;
    private char currentTurn;
    private int moveCount;
    private boolean finished;

    public GameEngine(int size) {
        if (size < WIN_LENGTH) {
            throw new IllegalArgumentException("Kích thước bàn cờ tối thiểu phải là " + WIN_LENGTH);
        }
        this.size = size;
        this.board = new char[size][size];
        reset();
    }

    public synchronized void reset() {
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                board[r][c] = EMPTY;
            }
        }
        this.currentTurn = SYMBOL_X;
        this.moveCount = 0;
        this.finished = false;
    }

    public synchronized int getSize() {
        return size;
    }

    public synchronized char getCurrentTurn() {
        return currentTurn;
    }

    public synchronized boolean isFinished() {
        return finished;
    }

    public synchronized void markFinished() {
        this.finished = true;
    }

    public synchronized char getCell(int row, int col) {
        if (row < 0 || row >= size || col < 0 || col >= size) {
            return EMPTY;
        }
        return board[row][col];
    }

    /**
     * Thực hiện nước đi tại (row, col) với quân cờ symbol ('X' hoặc 'O').
     */
    public synchronized MoveResult makeMove(int row, int col, char symbol) {
        if (finished) {
            return MoveResult.invalid("Ván đấu đã kết thúc.");
        }
        if (symbol != SYMBOL_X && symbol != SYMBOL_O) {
            return MoveResult.invalid("Quân cờ không hợp lệ.");
        }
        if (symbol != currentTurn) {
            return MoveResult.invalid("Chưa tới lượt của bạn.");
        }
        if (row < 0 || row >= size || col < 0 || col >= size) {
            return MoveResult.invalid("Tọa độ nước đi nằm ngoài bàn cờ.");
        }
        if (board[row][col] != EMPTY) {
            return MoveResult.invalid("Ô này đã có quân cờ.");
        }

        board[row][col] = symbol;
        moveCount++;

        List<int[]> winLine = findWinningLine(row, col, symbol);
        if (!winLine.isEmpty()) {
            finished = true;
            return MoveResult.win(symbol, winLine);
        }

        if (moveCount >= size * size) {
            finished = true;
            return MoveResult.draw();
        }

        currentTurn = (currentTurn == SYMBOL_X) ? SYMBOL_O : SYMBOL_X;
        return MoveResult.valid(currentTurn);
    }

    /**
     * Kiểm tra 4 trục (ngang, dọc, chéo chính, chéo phụ) qua ô vừa đánh.
     * Trả về danh sách các tọa độ [row, col] tạo thành chuỗi thắng (>= 5 ô), hoặc rỗng nếu chưa thắng.
     */
    private List<int[]> findWinningLine(int row, int col, char symbol) {
        int[][] directions = {
                {0, 1},  // Ngang
                {1, 0},  // Dọc
                {1, 1},  // Chéo chính (\)
                {1, -1}  // Chéo phụ (/)
        };

        for (int[] dir : directions) {
            List<int[]> line = new ArrayList<>();
            line.add(new int[]{row, col});

            // Quét theo chiều dương
            int r = row + dir[0];
            int c = col + dir[1];
            while (r >= 0 && r < size && c >= 0 && c < size && board[r][c] == symbol) {
                line.add(new int[]{r, c});
                r += dir[0];
                c += dir[1];
            }

            // Quét theo chiều âm
            r = row - dir[0];
            c = col - dir[1];
            while (r >= 0 && r < size && c >= 0 && c < size && board[r][c] == symbol) {
                line.add(0, new int[]{r, c});
                r -= dir[0];
                c -= dir[1];
            }

            if (line.size() >= WIN_LENGTH) {
                return line;
            }
        }
        return Collections.emptyList();
    }

    /**
     * Kết quả trả về sau khi kiểm tra 1 nước đi.
     */
    public static class MoveResult {
        private final boolean valid;
        private final String errorMessage;
        private final boolean win;
        private final boolean draw;
        private final char winnerSymbol;
        private final char nextTurn;
        private final List<int[]> winningCells;

        private MoveResult(boolean valid, String errorMessage, boolean win, boolean draw,
                           char winnerSymbol, char nextTurn, List<int[]> winningCells) {
            this.valid = valid;
            this.errorMessage = errorMessage;
            this.win = win;
            this.draw = draw;
            this.winnerSymbol = winnerSymbol;
            this.nextTurn = nextTurn;
            this.winningCells = winningCells != null ? winningCells : Collections.emptyList();
        }

        public static MoveResult invalid(String msg) {
            return new MoveResult(false, msg, false, false, EMPTY, EMPTY, null);
        }

        public static MoveResult valid(char nextTurn) {
            return new MoveResult(true, null, false, false, EMPTY, nextTurn, null);
        }

        public static MoveResult win(char winnerSymbol, List<int[]> cells) {
            return new MoveResult(true, null, true, false, winnerSymbol, EMPTY, cells);
        }

        public static MoveResult draw() {
            return new MoveResult(true, null, false, true, EMPTY, EMPTY, null);
        }

        public boolean isValid() {
            return valid;
        }

        public String getErrorMessage() {
            return errorMessage;
        }

        public boolean isWin() {
            return win;
        }

        public boolean isDraw() {
            return draw;
        }

        public char getWinnerSymbol() {
            return winnerSymbol;
        }

        public char getNextTurn() {
            return nextTurn;
        }

        public List<int[]> getWinningCells() {
            return winningCells;
        }
    }
}
