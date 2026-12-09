package com.caro.server.service;

/**
 * Tính điểm xếp hạng Elo chuẩn (hệ số K = 32).
 */
public final class EloCalculator {
    private static final int K_FACTOR = 32;

    private EloCalculator() {}

    /**
     * Tính cặp điểm Elo mới [newEloA, newEloB].
     *
     * @param eloA   Elo hiện tại của người chơi A
     * @param eloB   Elo hiện tại của người chơi B
     * @param scoreA 1.0 nếu A thắng, 0.5 nếu hòa, 0.0 nếu A thua
     * @return mảng 2 phần tử {newEloA, newEloB}
     */
    public static int[] calculate(int eloA, int eloB, double scoreA) {
        double expectedA = 1.0 / (1.0 + Math.pow(10.0, (eloB - eloA) / 400.0));
        double expectedB = 1.0 - expectedA;
        double scoreB = 1.0 - scoreA;

        int newEloA = (int) Math.round(eloA + K_FACTOR * (scoreA - expectedA));
        int newEloB = (int) Math.round(eloB + K_FACTOR * (scoreB - expectedB));

        return new int[]{Math.max(100, newEloA), Math.max(100, newEloB)};
    }
}
