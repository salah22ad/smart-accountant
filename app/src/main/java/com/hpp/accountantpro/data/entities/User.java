package com.hpp.accountantpro.data.entities;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import com.google.firebase.database.PropertyName;
import com.google.gson.annotations.SerializedName;

@Entity(tableName = "users")
public class User extends BaseEntity {

    // --- البيانات الشخصية ---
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
    public String roleTitle; // "مدير"، "كاشير"

    @ColumnInfo(name = "is_active")
    @PropertyName("is_active")
    @SerializedName("is_active")
    public boolean isActive = true;

    @ColumnInfo(name = "is_super_admin")
    @PropertyName("is_super_admin")
    @SerializedName("is_super_admin")
    public boolean isSuperAdmin = false;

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

    @ColumnInfo(name = "perm_view_cost")
    @PropertyName("perm_view_cost")
    @SerializedName("perm_view_cost")
    public boolean canViewCostPrice; // صلاحية حساسة جداً

    @ColumnInfo(name = "perm_inv_access")
    @PropertyName("perm_inv_access")
    @SerializedName("perm_inv_access")
    public boolean canAccessInventory;

    @ColumnInfo(name = "perm_inv_edit_stock")
    @PropertyName("perm_inv_edit_stock")
    @SerializedName("perm_inv_edit_stock")
    public boolean canEditStock; // للجرد والتسوية

    // ==========================================
    // 3. صلاحيات المالية والإدارة
    // ==========================================
    @ColumnInfo(name = "perm_fin_view_capital")
    @PropertyName("perm_fin_view_capital")
    @SerializedName("perm_fin_view_capital")
    public boolean canViewCapital; // رؤية رأس المال والأرباح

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

    @ColumnInfo(name = "perm_admin_manage_users")
    @PropertyName("perm_admin_manage_users")
    @SerializedName("perm_admin_manage_users")
    public boolean canManageUsers;

    @ColumnInfo(name = "perm_admin_settings")
    @PropertyName("perm_admin_settings")
    @SerializedName("perm_admin_settings")
    public boolean canAccessSettings;

    public User() { super(); }
}