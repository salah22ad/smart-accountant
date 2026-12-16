package com.hpp.accountantpro.data.dao;

import androidx.room.Dao;
import androidx.room.Query;

import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Voucher;

import java.util.List;

@Dao
public interface ReportsDao {

    // ============================================================
    // 1. تقارير المبيعات (Sales Reports)
    // ============================================================

    // المبيعات حسب العميل
    @Query("SELECT p.name as name, COUNT(h.id) as count, SUM(h.net_amount) as total " +
            "FROM invoice_headers h JOIN partners p ON h.partner_id = p.id " +
            "WHERE h.type = 'SALES' AND h.status = 'POSTED' AND h.date BETWEEN :from AND :to " +
            "GROUP BY p.id")
    List<ReportRow> getSalesByCustomer(long from, long to);

    // المبيعات حسب الصنف
    @Query("SELECT p.name as name, SUM(d.quantity * CASE WHEN d.conversion_factor > 0 THEN d.conversion_factor ELSE 1.0 END) as count, SUM(d.total) as total " +
            "FROM invoice_details d " +
            "JOIN invoice_headers h ON d.invoice_id = h.id " +
            "JOIN products p ON d.product_id = p.id " +
            "WHERE h.type = 'SALES' AND h.status = 'POSTED' AND h.date BETWEEN :from AND :to " +
            "GROUP BY p.id")
    List<ReportRow> getSalesByProduct(long from, long to);

    // ============================================================
    // 2. تقارير المشتريات (Purchase Reports)
    // ============================================================

    // المشتريات حسب المورد
    @Query("SELECT p.name as name, COUNT(h.id) as count, SUM(h.net_amount) as total " +
            "FROM invoice_headers h JOIN partners p ON h.partner_id = p.id " +
            "WHERE h.type = 'PURCHASE' AND h.status = 'POSTED' AND h.date BETWEEN :from AND :to " +
            "GROUP BY p.id")
    List<ReportRow> getPurchasesBySupplier(long from, long to);

    // المشتريات حسب الصنف
    @Query("SELECT p.name as name, SUM(d.quantity * CASE WHEN d.conversion_factor > 0 THEN d.conversion_factor ELSE 1.0 END) as count, SUM(d.total) as total " +
            "FROM invoice_details d " +
            "JOIN invoice_headers h ON d.invoice_id = h.id " +
            "JOIN products p ON d.product_id = p.id " +
            "WHERE h.type = 'PURCHASE' AND h.status = 'POSTED' AND h.date BETWEEN :from AND :to " +
            "GROUP BY p.id")
    List<ReportRow> getPurchasesByProduct(long from, long to);

    // ============================================================
    // 3. تقارير المخزون (Inventory Reports)
    // ============================================================

    // تقييم المخزون (الكمية * التكلفة)
    @Query("SELECT p.name as name, SUM(s.quantity) as count, (SUM(s.quantity) * p.cost_price) as total " +
            "FROM stock_balances s JOIN products p ON s.product_id = p.id " +
            "GROUP BY p.id HAVING count > 0")
    List<ReportRow> getInventoryValuation();

    // النواقص (تحت حد الطلب)
    @Query("SELECT p.name as name, s.quantity as count, p.min_stock_alert as total " +
            "FROM stock_balances s JOIN products p ON s.product_id = p.id " +
            "WHERE s.quantity <= p.min_stock_alert")
    List<ReportRow> getLowStockItems();

    // ============================================================
    // 4. كشف الحساب (Account Statement) - تم التحديث لـ String UUID
    // ============================================================

    // جلب فواتير العميل/المورد (تحديث partnerId إلى String)
    @Query("SELECT * FROM invoice_headers WHERE partner_id = :partnerId AND status = 'POSTED' AND date BETWEEN :from AND :to")
    List<InvoiceHeader> getPartnerInvoices(String partnerId, long from, long to);

    // جلب سندات العميل/المورد (تحديث partnerId إلى String)
    @Query("SELECT * FROM vouchers WHERE partner_id = :partnerId AND date BETWEEN :from AND :to")
    List<Voucher> getPartnerVouchers(String partnerId, long from, long to);

    // ============================================================
    // 5. الملخصات المالية (Dashboard & Summary Cards) - جديد
    // ============================================================

    // ملخص المبيعات (عدد وقيمة) لفترة محددة
    @Query("SELECT 'TOTAL_SALES' as name, COUNT(*) as count, COALESCE(SUM(net_amount), 0.0) as total " +
            "FROM invoice_headers " +
            "WHERE type = 'SALES' AND status = 'POSTED' AND date BETWEEN :from AND :to")
    ReportRow getDailySalesSummary(long from, long to);

    // ملخص المشتريات (عدد وقيمة) لفترة محددة
    @Query("SELECT 'TOTAL_PURCHASES' as name, COUNT(*) as count, COALESCE(SUM(net_amount), 0.0) as total " +
            "FROM invoice_headers " +
            "WHERE type = 'PURCHASE' AND status = 'POSTED' AND date BETWEEN :from AND :to")
    ReportRow getDailyPurchasesSummary(long from, long to);

    // --- كلاس مساعد لاستقبال البيانات التجميعية ---
    public static class ReportRow {
        public String name;  // الاسم (اسم العميل، الصنف، أو عنوان الملخص)
        public double count; // العدد أو الكمية
        public double total; // القيمة الإجمالية
    }
}