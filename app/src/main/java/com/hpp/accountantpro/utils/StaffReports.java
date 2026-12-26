package com.hpp.accountantpro.utils;

import com.hpp.accountantpro.data.entities.User;

public final class StaffReports {
    private StaffReports() {}

    // Same categories as ReportsActivity. Keep a denied role scoped even if permissions change.
    public static int category(User user) {
        if (user == null || user.isSuperAdmin) return 0;
        if ("CASHIER".equals(user.roleCode) || "SALES_REP".equals(user.roleCode)) return 1;
        if ("PURCHASE_REP".equals(user.roleCode)) return 2;
        if ("STORE_KEEPER".equals(user.roleCode)) return 3;
        return 0;
    }

    public static boolean allowed(User user) {
        switch (category(user)) {
            case 1: return user.canViewMySales;
            case 2: return user.canAccessPurchases;
            case 3: return user.canAccessInventory;
            default: return user != null && (user.isSuperAdmin || user.canViewReports);
        }
    }
}
