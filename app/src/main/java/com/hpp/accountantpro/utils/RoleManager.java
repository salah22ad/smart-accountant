package com.hpp.accountantpro.utils;

import com.hpp.accountantpro.R;
import android.content.Context;
import com.hpp.accountantpro.data.entities.User;

public class RoleManager {

    public static void applyTemplate(User user, String roleType) {
        applyTemplate(null, user, roleType);
    }

    public static void applyTemplate(Context context, User user, String roleType) {
        // 1. تصفير كل شيء أولاً
        resetPermissions(user);

        // 2. تطبيق القالب
        switch (roleType) {
            case "CASHIER":
                user.roleTitle = context != null ? context.getString(R.string.role_cashier) : "Cashier";
                user.canOpenPOS = true;
                user.canViewMySales = true;
                user.canApplyDiscount = false; // افتراضياً لا، المدير يعدلها
                break;

            case "STORE_KEEPER":
                user.roleTitle = context != null ? context.getString(R.string.role_store_keeper) : "Store Keeper";
                user.canAccessInventory = true;
                user.canEditStock = true; // للجرد
                user.canAccessPurchases = true; // لعمل طلبات شراء
                break;

            case "ACCOUNTANT":
                user.roleTitle = context != null ? context.getString(R.string.role_accountant) : "Accountant";
                user.canAccessPurchases = true;
                user.canViewCostPrice = true;
                user.canViewCapital = true;
                user.canAddExpense = true;
                break;

            case "ADMIN":
                user.roleTitle = context != null ? context.getString(R.string.system_admin) : "System Admin";
                user.isSuperAdmin = false;
                grantAllPermissions(user);
                break;
        }
    }

    private static void resetPermissions(User user) {
        user.canOpenPOS = false;
        user.canApplyDiscount = false;
        user.canChangePrice = false;
        user.canDeleteItem = false;
        user.canDoReturn = false;
        user.canViewMySales = false;
        user.canAccessPurchases = false;
        user.canViewCostPrice = false;
        user.canAccessInventory = false;
        user.canEditStock = false;
        user.canViewCapital = false;
        user.canAddExpense = false;
        user.canManageUsers = false;
        user.canAccessSettings = false;
    }

    private static void grantAllPermissions(User user) {
        user.canOpenPOS = true;
        user.canApplyDiscount = true;
        user.canChangePrice = true;
        user.canDeleteItem = true;
        user.canDoReturn = true;
        user.canViewMySales = true;
        user.canAccessPurchases = true;
        user.canViewCostPrice = true;
        user.canAccessInventory = true;
        user.canEditStock = true;
        user.canViewCapital = true;
        user.canAddExpense = true;
        user.canManageUsers = true;
        user.canAccessSettings = true;
    }
}