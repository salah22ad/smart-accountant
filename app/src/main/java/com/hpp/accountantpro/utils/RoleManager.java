package com.hpp.accountantpro.utils;

import android.content.Context;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.User;

public class RoleManager {

    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_ACCOUNTANT = "ACCOUNTANT";
    public static final String ROLE_CASHIER = "CASHIER";
    public static final String ROLE_STORE_KEEPER = "STORE_KEEPER";
    public static final String ROLE_PURCHASE_REP = "PURCHASE_REP";
    public static final String ROLE_SALES_REP = "SALES_REP";
    public static final String ROLE_AUDITOR = "AUDITOR";

    /**
     * دليل الحسابات محصور بمدير النظام والمحاسب فقط وفق حوكمة SAP.
     */
    public static boolean canAccessChartOfAccounts(User user) {
        if (user == null) return false;
        if (user.isSuperAdmin) return true;
        if (ROLE_ADMIN.equalsIgnoreCase(user.roleCode)) return true;
        if (ROLE_ACCOUNTANT.equalsIgnoreCase(user.roleCode)) return true;
        return user.canManageAccounts;
    }

    public static void applyTemplate(User user, String roleType) {
        applyTemplate(null, user, roleType);
    }

    public static void applyTemplate(Context context, User user, String roleType) {
        if (user == null || roleType == null) return;
        resetPermissions(user);
        user.roleCode = roleType;

        switch (roleType) {
            case ROLE_CASHIER:
                user.requireShiftOpening = true;
                user.roleTitle = context != null ? context.getString(R.string.role_cashier) : "Cashier";
                user.canOpenPOS = true;
                user.canApplyDiscount = true;
                user.maxDiscountPercent = 5.0;
                user.canViewMySales = true;
                user.canCreateReceipt = true;
                user.canCloseShift = true;
                break;

            case ROLE_SALES_REP:
                user.roleTitle = context != null ? context.getString(R.string.role_sales_rep) : "Sales Representative";
                user.canOpenPOS = true;
                user.canApplyDiscount = true;
                user.maxDiscountPercent = 10.0;
                user.canViewMySales = true;
                user.canCreateReceipt = true;
                user.canDoReturn = true;
                break;

            case ROLE_PURCHASE_REP:
                user.roleTitle = context != null ? context.getString(R.string.role_purchase_rep) : "Purchasing representative";
                user.canAccessPurchases = true;
                user.canAddPurchaseInvoice = true;
                user.canDoPurchaseReturn = true;
                user.canCreatePayment = true;
                user.canCloseShift = true;
                break;

            case ROLE_STORE_KEEPER:
                user.roleTitle = context != null ? context.getString(R.string.role_store_keeper) : "Store Keeper";
                user.canAccessInventory = true;
                user.canEditStock = true;
                user.canAccessPurchases = true;
                user.canAddPurchaseInvoice = true;
                user.canDoPurchaseReturn = true;
                break;

            case ROLE_ACCOUNTANT:
                user.roleTitle = context != null ? context.getString(R.string.role_accountant) : "Accountant";
                user.canOpenPOS = true;
                user.canViewMySales = true;
                user.canViewOthersSales = true;
                user.canDoReturn = true;
                user.canAccessPurchases = true;
                user.canAddPurchaseInvoice = true;
                user.canDoPurchaseReturn = true;
                user.canViewCostPrice = true;
                user.canAccessInventory = true;
                user.canViewCapital = true;
                user.canViewReports = true;
                user.canAddExpense = true;
                user.canCreateReceipt = true;
                user.canCreatePayment = true;
                user.canTransferBoxes = true;
                user.canCloseShift = true;
                user.canManageAccounts = true;
                user.canManageJournals = true;
                user.canExportReports = true;
                user.maxDiscountPercent = 25.0;
                break;

            case ROLE_AUDITOR:
                user.roleTitle = context != null ? context.getString(R.string.role_auditor) : "Auditor";
                user.canViewMySales = true;
                user.canViewOthersSales = true;
                user.canViewCostPrice = true;
                user.canViewCapital = true;
                user.canViewReports = true;
                user.canExportReports = true;
                break;

            case ROLE_ADMIN:
                user.roleTitle = context != null ? context.getString(R.string.system_admin) : "System Admin";
                grantAllPermissions(user);
                break;
        }
    }

    public static void resetPermissions(User user) {
        if (user == null) return;
        user.maxDiscountPercent = 0.0;

        user.canOpenPOS = false;
        user.canApplyDiscount = false;
        user.canChangePrice = false;
        user.canDeleteItem = false;
        user.canDoReturn = false;
        user.canViewMySales = false;
        user.canViewOthersSales = false;

        user.canAccessPurchases = false;
        user.canAddPurchaseInvoice = false;
        user.canDoPurchaseReturn = false;
        user.canViewCostPrice = false;
        user.canAccessInventory = false;
        user.canEditStock = false;

        user.canViewCapital = false;
        user.canViewReports = false;
        user.canAddExpense = false;
        user.canCreateReceipt = false;
        user.canCreatePayment = false;
        user.canTransferBoxes = false;
        user.canCloseShift = false;
        user.requireShiftOpening = false;
        user.useTransitAccountOnShiftClose = false;
        user.canManageAccounts = false;
        user.canManageJournals = false;
        user.canExportReports = false;

        user.canManageUsers = false;
        user.canAccessSettings = false;
        user.canManageBackup = false;
    }

    public static void grantAllPermissions(User user) {
        if (user == null) return;
        user.maxDiscountPercent = 100.0;

        user.canOpenPOS = true;
        user.canApplyDiscount = true;
        user.canChangePrice = true;
        user.canDeleteItem = true;
        user.canDoReturn = true;
        user.canViewMySales = true;
        user.canViewOthersSales = true;

        user.canAccessPurchases = true;
        user.canAddPurchaseInvoice = true;
        user.canDoPurchaseReturn = true;
        user.canViewCostPrice = true;
        user.canAccessInventory = true;
        user.canEditStock = true;

        user.canViewCapital = true;
        user.canViewReports = true;
        user.canAddExpense = true;
        user.canCreateReceipt = true;
        user.canCreatePayment = true;
        user.canTransferBoxes = true;
        user.canCloseShift = true;
        user.canManageAccounts = true;
        user.canManageJournals = true;
        user.canExportReports = true;

        user.canManageUsers = true;
        user.canAccessSettings = true;
        user.canManageBackup = true;
    }
}
