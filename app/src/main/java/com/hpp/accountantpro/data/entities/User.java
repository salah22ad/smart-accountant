package com.hpp.accountantpro.data.entities;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import com.google.firebase.database.PropertyName;
import com.google.gson.annotations.SerializedName;

@Entity(tableName = "users")
public class User extends BaseEntity {

    // --- البيانات الشخصية والتعريفية ---
    @ColumnInfo(name = "full_name")
    @PropertyName("full_name")
    @SerializedName("full_name")
    public String fullName;

    @ColumnInfo(name = "username")
    @PropertyName("username")
    @SerializedName("username")
    public String username;

    @ColumnInfo(name = "password_hash")
    @PropertyName("password_hash")
    @SerializedName("password_hash")
    public String passwordHash;

    @ColumnInfo(name = "role_title")
    @PropertyName("role_title")
    @SerializedName("role_title")
    public String roleTitle;

    @ColumnInfo(name = "role_code")
    @PropertyName("role_code")
    @SerializedName("role_code")
    public String roleCode; // ADMIN, ACCOUNTANT, CASHIER, STORE_KEEPER, SALES_REP, AUDITOR

    @ColumnInfo(name = "phone")
    @PropertyName("phone")
    @SerializedName("phone")
    public String phone;

    @ColumnInfo(name = "email")
    @PropertyName("email")
    @SerializedName("email")
    public String email;

    @ColumnInfo(name = "default_box_id")
    @PropertyName("default_box_id")
    @SerializedName("default_box_id")
    public String defaultBoxId;

    @ColumnInfo(name = "default_store_id")
    @PropertyName("default_store_id")
    @SerializedName("default_store_id")
    public String defaultStoreId;

    @ColumnInfo(name = "max_discount_percent")
    @PropertyName("max_discount_percent")
    @SerializedName("max_discount_percent")
    public double maxDiscountPercent = 0.0;

    @ColumnInfo(name = "is_active")
    @PropertyName("is_active")
    @SerializedName("is_active")
    public boolean isActive = true;

    @ColumnInfo(name = "is_super_admin")
    @PropertyName("is_super_admin")
    @SerializedName("is_super_admin")
    public boolean isSuperAdmin = false;

    @ColumnInfo(name = "max_devices")
    @PropertyName("max_devices")
    @SerializedName("max_devices")
    public int maxDevices = 1;

    @ColumnInfo(name = "job_description")
    @PropertyName("job_description")
    @SerializedName("job_description")
    public String jobDescription;

    @ColumnInfo(name = "employee_id")
    @PropertyName("employee_id")
    @SerializedName("employee_id")
    public String employeeId;

    // ==========================================
    // 1. صلاحيات المبيعات (POS)
    // ==========================================
    @ColumnInfo(name = "perm_pos_open")
    @PropertyName("perm_pos_open")
    @SerializedName("perm_pos_open")
    public boolean canOpenPOS;

    @ColumnInfo(name = "perm_pos_discount")
    @PropertyName("perm_pos_discount")
    @SerializedName("perm_pos_discount")
    public boolean canApplyDiscount;

    @ColumnInfo(name = "perm_pos_change_price")
    @PropertyName("perm_pos_change_price")
    @SerializedName("perm_pos_change_price")
    public boolean canChangePrice;

    @ColumnInfo(name = "perm_pos_delete_item")
    @PropertyName("perm_pos_delete_item")
    @SerializedName("perm_pos_delete_item")
    public boolean canDeleteItem;

    @ColumnInfo(name = "perm_pos_return")
    @PropertyName("perm_pos_return")
    @SerializedName("perm_pos_return")
    public boolean canDoReturn;

    @ColumnInfo(name = "perm_pos_view_reports")
    @PropertyName("perm_pos_view_reports")
    @SerializedName("perm_pos_view_reports")
    public boolean canViewMySales;

    @ColumnInfo(name = "perm_pos_view_others")
    @PropertyName("perm_pos_view_others")
    @SerializedName("perm_pos_view_others")
    public boolean canViewOthersSales;

    // ==========================================
    // 2. صلاحيات المشتريات والمخزون
    // ==========================================
    @ColumnInfo(name = "perm_pur_access")
    @PropertyName("perm_pur_access")
    @SerializedName("perm_pur_access")
    public boolean canAccessPurchases;

    @ColumnInfo(name = "perm_pur_add")
    @PropertyName("perm_pur_add")
    @SerializedName("perm_pur_add")
    public boolean canAddPurchaseInvoice;

    @ColumnInfo(name = "perm_pur_return")
    @PropertyName("perm_pur_return")
    @SerializedName("perm_pur_return")
    public boolean canDoPurchaseReturn;

    @ColumnInfo(name = "perm_view_cost")
    @PropertyName("perm_view_cost")
    @SerializedName("perm_view_cost")
    public boolean canViewCostPrice;

    @ColumnInfo(name = "perm_inv_access")
    @PropertyName("perm_inv_access")
    @SerializedName("perm_inv_access")
    public boolean canAccessInventory;

    @ColumnInfo(name = "perm_inv_edit_stock")
    @PropertyName("perm_inv_edit_stock")
    @SerializedName("perm_inv_edit_stock")
    public boolean canEditStock;

    // ==========================================
    // 3. صلاحيات الخزينة والمالية والمحاسبة
    // ==========================================
    @ColumnInfo(name = "perm_fin_view_capital")
    @PropertyName("perm_fin_view_capital")
    @SerializedName("perm_fin_view_capital")
    public boolean canViewCapital;

    @ColumnInfo(name = "perm_view_reports")
    @PropertyName("perm_view_reports")
    @SerializedName("perm_view_reports")
    public boolean canViewReports;

    @ColumnInfo(name = "perm_fin_add_expense")
    @PropertyName("perm_fin_add_expense")
    @SerializedName("perm_fin_add_expense")
    public boolean canAddExpense;

    @ColumnInfo(name = "perm_fin_receipt")
    @PropertyName("perm_fin_receipt")
    @SerializedName("perm_fin_receipt")
    public boolean canCreateReceipt;

    @ColumnInfo(name = "perm_fin_payment")
    @PropertyName("perm_fin_payment")
    @SerializedName("perm_fin_payment")
    public boolean canCreatePayment;

    @ColumnInfo(name = "perm_fin_transfer")
    @PropertyName("perm_fin_transfer")
    @SerializedName("perm_fin_transfer")
    public boolean canTransferBoxes;

    @ColumnInfo(name = "perm_fin_close_shift")
    @PropertyName("perm_fin_close_shift")
    @SerializedName("perm_fin_close_shift")
    public boolean canCloseShift;

    @ColumnInfo(name = "perm_acc_chart")
    @PropertyName("perm_acc_chart")
    @SerializedName("perm_acc_chart")
    public boolean canManageAccounts;

    @ColumnInfo(name = "perm_acc_journal")
    @PropertyName("perm_acc_journal")
    @SerializedName("perm_acc_journal")
    public boolean canManageJournals;

    @ColumnInfo(name = "perm_rep_export")
    @PropertyName("perm_rep_export")
    @SerializedName("perm_rep_export")
    public boolean canExportReports;

    // ==========================================
    // 4. صلاحيات الإدارة والنظام
    // ==========================================
    @ColumnInfo(name = "perm_admin_manage_users")
    @PropertyName("perm_admin_manage_users")
    @SerializedName("perm_admin_manage_users")
    public boolean canManageUsers;

    @ColumnInfo(name = "perm_admin_settings")
    @PropertyName("perm_admin_settings")
    @SerializedName("perm_admin_settings")
    public boolean canAccessSettings;

    @ColumnInfo(name = "perm_admin_backup")
    @PropertyName("perm_admin_backup")
    @SerializedName("perm_admin_backup")
    public boolean canManageBackup;

    public User() { super(); }
}
