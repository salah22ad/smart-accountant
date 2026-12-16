package com.hpp.accountantpro.utils;

import androidx.annotation.Nullable;
import com.hpp.accountantpro.data.entities.User;

/**
 * محرك ضوابط نقطة البيع وإعدادات الفواتير (POS Guardrails):
 * 1. منع البيع بأقل من التكلفة (KEY_PREVENT_SELL_BELOW_COST).
 * 2. فحص سقف الخصم المسموح للموظف (User.canApplyDiscount + User.maxDiscountPercent).
 * 3. فحص المخزون السالب (KEY_ALLOW_NEGATIVE_STOCK + استثناء الأصناف الخدمية SERVICE).
 */
public final class PosGuardHelper {

    private PosGuardHelper() {}

    public static boolean isSellingBelowCostBlocked(boolean preventSellBelowCost, double unitPrice, double costPrice) {
        if (!preventSellBelowCost) return false;
        if (costPrice <= 0.0) return false;
        return unitPrice + 0.0001 < costPrice;
    }

    public static double calculateDiscountPercent(double subTotal, double discountAmount) {
        if (subTotal <= 0.0 || discountAmount <= 0.0) return 0.0;
        return (discountAmount / subTotal) * 100.0;
    }

    public static boolean isDiscountAllowed(@Nullable User user, double subTotal, double discountAmount) {
        if (discountAmount <= 0.0001) return true;
        if (subTotal <= 0.0) return false;
        if (discountAmount > subTotal + 0.0001) return false;
        if (user == null || user.isSuperAdmin) return true;
        if (!user.canApplyDiscount) return false;
        double maxPct = Math.max(0.0, user.maxDiscountPercent);
        double actualPct = calculateDiscountPercent(subTotal, discountAmount);
        return actualPct <= maxPct + 0.01;
    }

    public static boolean isStockSufficient(boolean allowNegativeStock,
                                            @Nullable String productType,
                                            double requestedQty,
                                            double availableStock) {
        if (allowNegativeStock) return true;
        if ("SERVICE".equals(productType)) return true;
        return requestedQty <= availableStock + 0.0001;
    }
}
