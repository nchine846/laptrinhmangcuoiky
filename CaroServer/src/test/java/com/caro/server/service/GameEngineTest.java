package com.caro.server.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GameEngineTest {

    @Test
    void testHorizontalWin() {
        GameEngine engine = new GameEngine(15);
        for (int c = 0; c < 4; c++) {
            assertTrue(engine.makeMove(7, c, 'X').isValid());
            assertTrue(engine.makeMove(8, c, 'O').isValid());
        }
        GameEngine.MoveResult win = engine.makeMove(7, 4, 'X');
        assertTrue(win.isValid());
        assertTrue(win.isWin());
        assertEquals('X', win.getWinnerSymbol());
        assertEquals(5, win.getWinningCells().size());
        assertTrue(engine.isFinished());
    }

    @Test
    void testVerticalWin() {
        GameEngine engine = new GameEngine(15);
        for (int r = 0; r < 4; r++) {
            assertTrue(engine.makeMove(r, 3, 'X').isValid());
            assertTrue(engine.makeMove(r, 4, 'O').isValid());
        }
        GameEngine.MoveResult win = engine.makeMove(4, 3, 'X');
        assertTrue(win.isWin());
        assertEquals('X', win.getWinnerSymbol());
        assertEquals(5, win.getWinningCells().size());
    }

    @Test
    void testMainDiagonalWin() {
        GameEngine engine = new GameEngine(15);
        for (int i = 0; i < 4; i++) {
            assertTrue(engine.makeMove(i, i, 'X').isValid());
            assertTrue(engine.makeMove(i, i + 1, 'O').isValid());
        }
        GameEngine.MoveResult win = engine.makeMove(4, 4, 'X');
        assertTrue(win.isWin());
        assertEquals('X', win.getWinnerSymbol());
    }

    @Test
    void testAntiDiagonalWinForO() {
        GameEngine engine = new GameEngine(15);
        assertTrue(engine.makeMove(0, 0, 'X').isValid());
        assertTrue(engine.makeMove(0, 10, 'O').isValid());
        assertTrue(engine.makeMove(0, 1, 'X').isValid());
        assertTrue(engine.makeMove(1, 9, 'O').isValid());
        assertTrue(engine.makeMove(0, 2, 'X').isValid());
        assertTrue(engine.makeMove(2, 8, 'O').isValid());
        assertTrue(engine.makeMove(0, 3, 'X').isValid());
        assertTrue(engine.makeMove(3, 7, 'O').isValid());
        assertTrue(engine.makeMove(1, 0, 'X').isValid());
        GameEngine.MoveResult win = engine.makeMove(4, 6, 'O');
        assertTrue(win.isWin());
        assertEquals('O', win.getWinnerSymbol());
        assertEquals(5, win.getWinningCells().size());
    }

    @Test
    void testInvalidMovesWrongTurnAndOccupied() {
        GameEngine engine = new GameEngine(15);
        // O đi trước -> sai lượt
        assertFalse(engine.makeMove(0, 0, 'O').isValid());
        // X đi hợp lệ
        assertTrue(engine.makeMove(5, 5, 'X').isValid());
        // O đánh trùng ô (5,5) -> không hợp lệ
        assertFalse(engine.makeMove(5, 5, 'O').isValid());
        // Ngoài biên -> không hợp lệ
        assertFalse(engine.makeMove(-1, 0, 'O').isValid());
        assertFalse(engine.makeMove(15, 0, 'O').isValid());
    }

    @Test
    void testEloCalculation() {
        int[] equalWin = EloCalculator.calculate(1000, 1000, 1.0);
        assertEquals(1016, equalWin[0]);
        assertEquals(984, equalWin[1]);

        int[] equalDraw = EloCalculator.calculate(1000, 1000, 0.5);
        assertEquals(1000, equalDraw[0]);
        assertEquals(1000, equalDraw[1]);
    }

    @Test
    void testHintSuggestsCenterOnEmptyBoard() {
        GameEngine engine = new GameEngine(15);
        int[] hint = engine.suggestBestMove('X');
        assertNotNull(hint);
        assertEquals(7, hint[0]);
        assertEquals(7, hint[1]);
    }

    @Test
    void testHintCompletesWinningFiveOrBlocksOpponent() {
        GameEngine engine = new GameEngine(15);
        // X có 4 quân liên tiếp (7,3)..(7,6), O ở hàng khác
        engine.makeMove(7, 3, 'X');
        engine.makeMove(0, 0, 'O');
        engine.makeMove(7, 4, 'X');
        engine.makeMove(0, 1, 'O');
        engine.makeMove(7, 5, 'X');
        engine.makeMove(0, 2, 'O');
        engine.makeMove(7, 6, 'X');

        // Đến lượt O: gợi ý cho O phải chặn 1 trong 2 đầu (7,2) hoặc (7,7)
        int[] blockHint = engine.suggestBestMove('O');
        assertNotNull(blockHint);
        assertEquals(7, blockHint[0]);
        assertTrue(blockHint[1] == 2 || blockHint[1] == 7);

        // Nếu O đánh chỗ khác, đến lượt X: gợi ý cho X phải đánh thắng ngay ở (7,2) hoặc (7,7)
        engine.makeMove(0, 3, 'O');
        int[] winHint = engine.suggestBestMove('X');
        assertNotNull(winHint);
        assertEquals(7, winHint[0]);
        assertTrue(winHint[1] == 2 || winHint[1] == 7);
    }

    @Test
    void testBlockTwoEndsRule() {
        GameEngine engine = new GameEngine(15, GameEngine.GameRule.BLOCK_TWO_ENDS);
        // O chặn đầu trái (7,2) và đầu phải (7,8); X điền đủ 5 quân từ (7,3) đến (7,7)
        assertTrue(engine.makeMove(7, 3, 'X').isValid());
        assertTrue(engine.makeMove(7, 2, 'O').isValid());
        assertTrue(engine.makeMove(7, 4, 'X').isValid());
        assertTrue(engine.makeMove(7, 8, 'O').isValid());
        assertTrue(engine.makeMove(7, 5, 'X').isValid());
        assertTrue(engine.makeMove(0, 0, 'O').isValid());
        assertTrue(engine.makeMove(7, 6, 'X').isValid());
        assertTrue(engine.makeMove(0, 1, 'O').isValid());

        // Đúng 5 quân bị O chặn cả 2 đầu -> CHƯA THẮNG theo luật Caro Việt Nam
        GameEngine.MoveResult blockedFive = engine.makeMove(7, 7, 'X');
        assertTrue(blockedFive.isValid());
        assertFalse(blockedFive.isWin());
        assertFalse(engine.isFinished());

        // Nhưng 5 quân theo chiều dọc chỉ chặn 0-1 đầu -> THẮNG bình thường
        assertTrue(engine.makeMove(0, 2, 'O').isValid());
        assertTrue(engine.makeMove(3, 5, 'X').isValid());
        assertTrue(engine.makeMove(0, 3, 'O').isValid());
        assertTrue(engine.makeMove(4, 5, 'X').isValid());
        assertTrue(engine.makeMove(1, 0, 'O').isValid());
        assertTrue(engine.makeMove(5, 5, 'X').isValid());
        assertTrue(engine.makeMove(1, 1, 'O').isValid());
        assertTrue(engine.makeMove(6, 5, 'X').isValid());
        // (3,5),(4,5),(5,5),(6,5),(7,5) -> 5 quân dọc thoáng 2 đầu!
        assertTrue(engine.isFinished());
    }
}
