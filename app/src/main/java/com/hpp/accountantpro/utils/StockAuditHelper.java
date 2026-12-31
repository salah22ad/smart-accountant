package com.hpp.accountantpro.utils;

/**
 * أدوات مساعدة صافية لحساب فروق جرد المخزون وتصنيف تواريخ انتهاء الصلاحية.
 */
public final class StockAuditHelper {

    public static final int EXPIRY_NONE = 0;
    public static final int EXPIRY_OK = 1;
    public static final int EXPIRY_SOON = 2;
    public static final int EXPIRY_EXPIRED = 3;

    public static final int DEFAULT_WARN_DAYS = 30;
    public static final long MILLIS_PER_DAY = 24L * 60L * 60L * 1000L;

    private StockAuditHelper() {}

    public static boolean matchesCount(double book, double actual, double cost,
                                       double current, double currentCost) {
        return Double.isFinite(book) && Double.isFinite(actual) && actual >= 0
                && Double.isFinite(cost) && cost >= 0
                && Math.abs(current - book) < 0.000001
                && Math.abs(currentCost - cost) < 0.000001;
    }

    public static double calculateVarianceQty(double bookQty, double actualQty) {
        return Math.round((actualQty - bookQty) * 100.0) / 100.0;
    }

    public static double calculateVarianceValue(double varianceQty, double unitCost) {
        return Math.round((varianceQty * Math.max(0.0, unitCost)) * 100.0) / 100.0;
    }

    public static int classifyExpiry(Long expiryDateMillis, long nowMillis, int warnDays) {
        if (expiryDateMillis == null || expiryDateMillis <= 0L) return EXPIRY_NONE;
        long diff = expiryDateMillis - nowMillis;
        if (diff <= 0L) return EXPIRY_EXPIRED;
        long warnMillis = Math.max(1, warnDays) * MILLIS_PER_DAY;
        if (diff <= warnMillis) return EXPIRY_SOON;
        return EXPIRY_OK;
    }

    public static int daysUntilExpiry(Long expiryDateMillis, long nowMillis) {
        if (expiryDateMillis == null || expiryDateMillis <= 0L) return Integer.MAX_VALUE;
        long diff = expiryDateMillis - nowMillis;
        if (diff <= 0L) {
            return (int) Math.floor((double) diff / MILLIS_PER_DAY);
        }
        return (int) Math.ceil((double) diff / MILLIS_PER_DAY);
    }

    public static long expiryThresholdMillis(long nowMillis, int warnDays) {
        return nowMillis + (Math.max(1, warnDays) * MILLIS_PER_DAY);
    }
}
