package com.gk.study.utils;

/**
 * 会员等级与折扣规则，供下单计价和会员中心共用。
 */
public final class MemberLevelUtils {

    private static final int[] THRESHOLDS = {500, 2000, 5000, 10000};
    private static final double[] DISCOUNTS = {1.00, 0.98, 0.95, 0.92, 0.90};

    private MemberLevelUtils() {
    }

    public static double discountByPoints(int points) {
        int level = levelCodeByPoints(points);
        return DISCOUNTS[level - 1];
    }

    public static int levelCodeByPoints(int points) {
        for (int i = THRESHOLDS.length - 1; i >= 0; i--) {
            if (points >= THRESHOLDS[i]) {
                return i + 2;
            }
        }
        return 1;
    }
}
