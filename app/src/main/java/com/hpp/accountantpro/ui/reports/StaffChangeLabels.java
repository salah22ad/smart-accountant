package com.hpp.accountantpro.ui.reports;

import com.hpp.accountantpro.R;

final class StaffChangeLabels {
    static int label(String key) {
        switch (key) {
            case "canOpenPOS": return R.string.can_open_pos;
            case "canApplyDiscount": return R.string.perm_pos_discount_label;
            case "canChangePrice": return R.string.perm_pos_change_price_label;
            case "canDeleteItem": return R.string.perm_pos_delete_item_label;
            case "canDoReturn": return R.string.perm_pos_return_label;
            case "canViewMySales": return R.string.perm_pos_view_sales_label;
            case "canViewOthersSales": return R.string.perm_pos_view_others_label;
            case "canAccessPurchases": return R.string.perm_pur_access_label;
            case "canAddPurchaseInvoice": return R.string.perm_pur_add_label;
            case "canDoPurchaseReturn": return R.string.perm_pur_return_label;
            case "canViewCostPrice": return R.string.perm_view_cost_label;
            case "canAccessInventory": return R.string.perm_inv_access_label;
            case "canEditStock": return R.string.perm_inv_edit_stock_label;
            case "canCreateReceipt": return R.string.perm_fin_receipt_label;
            case "canCreatePayment": return R.string.perm_fin_payment_label;
            case "canAddExpense": return R.string.perm_fin_expense_label;
            case "canTransferBoxes": return R.string.perm_fin_transfer_label;
            case "canCloseShift": return R.string.perm_fin_close_shift_label;
            case "requireShiftOpening": return R.string.perm_fin_require_shift_open_label;
            case "useTransitAccountOnShiftClose": return R.string.perm_fin_transit_shift_close_label;
            case "canManageAccounts": return R.string.perm_acc_chart_label;
            case "canManageJournals": return R.string.perm_acc_journal_label;
            case "canViewReports": return R.string.perm_view_reports_label;
            case "canViewCapital": return R.string.perm_fin_capital_label;
            case "canExportReports": return R.string.perm_rep_export_label;
            case "canManageUsers": return R.string.perm_admin_users_label;
            case "canAccessSettings": return R.string.perm_admin_settings_label;
            case "canManageBackup": return R.string.perm_admin_backup_label;
            case "name": return R.string.staff139_name;
            case "role": return R.string.staff139_role;
            case "employeeCode": return R.string.staff139_employee_code;
            case "isActive": return R.string.staff139_is_active;
            case "maxDiscountPercent": return R.string.staff139_max_discount_percent;
            case "max_devices": return R.string.staff139_max_devices;
            case "defaultStoreId": return R.string.staff139_default_store_id;
            case "defaultBoxId": return R.string.staff139_default_box_id;
            case "employeeId": return R.string.staff139_employee_id;
            default: return R.string.staff139_field;
        }
    }
}
