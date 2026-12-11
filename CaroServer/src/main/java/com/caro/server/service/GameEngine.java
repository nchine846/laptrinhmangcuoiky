package com.caro.server.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Tầng Service / GameLogic - Quản lý trạng thái bàn cờ Caro trên Server (Authoritative Server).
 * Kiểm tra tính hợp lệ nước đi, phát hiện 5 quân liên tiếp (ngang/dọc/chéo) và hòa.
 */
public class GameEngine {
    public enum GameRule {
        FREE_STYLE,      // Tự do: đủ 5 quân liên tiếp là thắng (kể cả bị chặn 2 đầu)
        BLOCK_TWO_ENDS;  // Caro Việt Nam: 5 quân liên tiếp bị đối thủ chặn cả 2 đầu chưa thắng

        public static GameRule fromString(String value) {
            if (value != null && "BLOCK_TWO_ENDS".equalsIgnoreCase(value.trim())) {
                return BLOCK_TWO_ENDS;
            }
            return FREE_STYLE;
        }
    }

    public static final char EMPTY = '\0';
    public static final char SYMBOL_X = 'X';
    public static final char SYMBOL_O = 'O';
    public static final int WIN_LENGTH = 5;

    private final int size;
    private final GameRule rule;
    private final char[][] board;
    private char currentTurn;
    private int moveCount;
    private boolean finished;

    public GameEngine(int size) {
        this(size, GameRule.FREE_STYLE);
    }

    public GameEngine(int size, GameRule rule) {
        if (size < WIN_LENGTH) {
            throw new IllegalArgumentException("Kích thước bàn cờ tối thiểu phải là " + WIN_LENGTH);
        }
        this.size = size;
        this.rule = rule != null ? rule : GameRule.FREE_STYLE;
        this.board = new char[size][size];
        reset();
    }

    public GameRule getRule() {
        return rule;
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
        char oppSymbol = (symbol == SYMBOL_X) ? SYMBOL_O : SYMBOL_X;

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
            boolean blockedPos = (r >= 0 && r < size && c >= 0 && c < size && board[r][c] == oppSymbol);

            // Quét theo chiều âm
            r = row - dir[0];
            c = col - dir[1];
            while (r >= 0 && r < size && c >= 0 && c < size && board[r][c] == symbol) {
                line.add(0, new int[]{r, c});
                r -= dir[0];
                c -= dir[1];
            }
            boolean blockedNeg = (r >= 0 && r < size && c >= 0 && c < size && board[r][c] == oppSymbol);

            if (line.size() >= WIN_LENGTH) {
                if (rule == GameRule.BLOCK_TWO_ENDS && line.size() == WIN_LENGTH && blockedPos && blockedNeg) {
                    // Luật Caro Việt Nam: đúng 5 quân bị đối thủ chặn 2 đầu -> chưa tính thắng
                    continue;
                }
                return line;
            }
        }
        return Collections.emptyList();
    }

    /**
     * Thuật toán AI Heuristic gợi ý nước đi tối ưu nhất cho người chơi `mySymbol`.
     * Ưu tiên: (1) Đánh thắng ngay 5 quân, (2) Chặn đối thủ thắng 5 quân,
     * (3) Tạo/chặn chuỗi 4 mở, (4) Tạo/chặn chuỗi 3 mở, (5) Ưu tiên gần trung tâm.
     */
    public synchronized int[] suggestBestMove(char mySymbol) {
        if (finished || (mySymbol != SYMBOL_X && mySymbol != SYMBOL_O)) {
            return null;
        }
        int center = size / 2;
        if (moveCount == 0) {
            return new int[]{center, center};
        }

        char oppSymbol = (mySymbol == SYMBOL_X) ? SYMBOL_O : SYMBOL_X;
        int bestRow = -1;
        int bestCol = -1;
        long bestScore = Long.MIN_VALUE;

        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (board[r][c] != EMPTY) {
                    continue;
                }
                if (!hasNeighborWithin(r, c, 2)) {
                    continue;
                }

                long attackScore = evaluateCell(r, c, mySymbol);
                long defenseScore = evaluateCell(r, c, oppSymbol);
                // Ưu tiên thắng ngay > chặn thua ngay > tấn công tốt hơn một chút so với phòng thủ
                long totalScore;
                if (attackScore >= 1_000_000L) {
                    totalScore = 10_000_000L + attackScore;
                } else if (defenseScore >= 1_000_000L) {
                    totalScore = 5_000_000L + defenseScore;
                } else {
                    totalScore = attackScore * 11 / 10 + defenseScore;
                }

                // Tie-breaker: gần trung tâm bàn cờ hơn
                int distToCenter = Math.abs(r - center) + Math.abs(c - center);
                totalScore -= distToCenter;

                if (totalScore > bestScore) {
                    bestScore = totalScore;
                    bestRow = r;
                    bestCol = c;
                }
            }
        }

        // Phòng trường hợp hiếm không có ô trống quanh quân cờ nào
        if (bestRow == -1) {
            for (int r = 0; r < size; r++) {
                for (int c = 0; c < size; c++) {
                    if (board[r][c] == EMPTY) {
                        return new int[]{r, c};
                    }
                }
            }
            return null;
        }

        return new int[]{bestRow, bestCol};
    }

    private boolean hasNeighborWithin(int row, int col, int radius) {
        int rMin = Math.max(0, row - radius);
        int rMax = Math.min(size - 1, row + radius);
        int cMin = Math.max(0, col - radius);
        int cMax = Math.min(size - 1, col + radius);
        for (int r = rMin; r <= rMax; r++) {
            for (int c = cMin; c <= cMax; c++) {
                if (board[r][c] != EMPTY) {
                    return true;
                }
            }
        }
        return false;
    }

    private long evaluateCell(int row, int col, char symbol) {
        int[][] directions = {{0, 1}, {1, 0}, {1, 1}, {1, -1}};
        long score = 0;

        for (int[] dir : directions) {
            int count = 1;
            int openEnds = 0;

            int r = row + dir[0];
            int c = col + dir[1];
            while (r >= 0 && r < size && c >= 0 && c < size && board[r][c] == symbol) {
                count++;
                r += dir[0];
                c += dir[1];
            }
            if (r >= 0 && r < size && c >= 0 && c < size && board[r][c] == EMPTY) {
                openEnds++;
            }

            r = row - dir[0];
            c = col - dir[1];
            while (r >= 0 && r < size && c >= 0 && c < size && board[r][c] == symbol) {
                count++;
                r -= dir[0];
                c -= dir[1];
            }
            if (r >= 0 && r < size && c >= 0 && c < size && board[r][c] == EMPTY) {
                openEnds++;
            }

            score += scorePattern(count, openEnds);
        }
        return score;
    }

    private long scorePattern(int count, int openEnds) {
        if (count >= 5) {
            if (rule == GameRule.BLOCK_TWO_ENDS && count == 5 && openEnds == 0) {
                return 500L; // Bị chặn 2 đầu không thắng theo luật Caro VN
            }
            return 1_000_000L;
        }
        if (count == 4) {
            if (openEnds == 2) return 100_000L;
            if (openEnds == 1) return 15_000L;
        }
        if (count == 3) {
            if (openEnds == 2) return 10_000L;
            if (openEnds == 1) return 1_500L;
        }
        if (count == 2) {
            if (openEnds == 2) return 500L;
            if (openEnds == 1) return 100L;
        }
        return openEnds == 2 ? 20L : 5L;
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
