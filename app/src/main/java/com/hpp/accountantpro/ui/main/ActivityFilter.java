package com.hpp.accountantpro.ui.main;

import java.util.Locale;
import com.hpp.accountantpro.ui.main.MainViewModel.ActivityItem;

enum ActivityFilter {
    ALL, SALES, PURCHASES, VOUCHERS, RETURNS;

    boolean matches(ActivityItem row, String query, boolean privateMode) {
        if (this != ALL && this != category(row)) return false;
        if (query.isEmpty()) return true;
        if ((row.title+" "+row.description).toLowerCase(Locale.ROOT).contains(query)) return true;
        String number = query.replace(",","").replace("٬","");
        return !privateMode && !number.isEmpty() && Double.isFinite(row.amount)
                && java.math.BigDecimal.valueOf(row.amount).toPlainString().contains(number);
    }

    private static ActivityFilter category(ActivityItem row) {
        if (row.isReturn) return RETURNS;
        switch (row.type) {
            case ActivityItem.TYPE_INVOICE: return SALES;
            case ActivityItem.TYPE_PURCHASE: return PURCHASES;
            case ActivityItem.TYPE_PAYMENT:
            case ActivityItem.TYPE_RECEIPT: return VOUCHERS;
            default: return ALL;
        }
    }
}
