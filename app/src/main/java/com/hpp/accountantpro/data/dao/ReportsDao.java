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
    @Query("SELECT COALESCE(NULLIF(TRIM(p.name), ''), 'عميل نقدي') as name, COALESCE(SUM(CASE WHEN h.type = 'SALES' THEN 1.0 ELSE 0.0 END), 0.0) as count, " +
            "COALESCE(SUM(CASE WHEN h.type = 'SALES' THEN COALESCE(h.net_amount, 0.0) ELSE -COALESCE(h.net_amount, 0.0) END), 0.0) as total " +
            "FROM invoice_headers h LEFT JOIN partners p ON h.partner_id = p.id " +
            "WHERE h.type IN ('SALES', 'SALES_RETURN') AND h.status = 'POSTED' AND h.is_deleted = 0 AND h.date BETWEEN :from AND :to " +
            "GROUP BY COALESCE(NULLIF(TRIM(h.partner_id), ''), '__CASH_CUSTOMER__') ORDER BY total DESC")
    List<ReportRow> getSalesByCustomer(long from, long to);

    @Query("SELECT COALESCE(NULLIF(TRIM(p.name), ''), :cashLabel) as name, COALESCE(SUM(CASE WHEN h.type = 'SALES' THEN 1.0 ELSE 0.0 END), 0.0) as count, " +
            "COALESCE(SUM(CASE WHEN h.type = 'SALES' THEN COALESCE(h.net_amount, 0.0) ELSE -COALESCE(h.net_amount, 0.0) END), 0.0) as total " +
            "FROM invoice_headers h LEFT JOIN partners p ON h.partner_id = p.id " +
            "WHERE h.type IN ('SALES', 'SALES_RETURN') AND h.status = 'POSTED' AND h.is_deleted = 0 AND h.date BETWEEN :from AND :to " +
            "GROUP BY COALESCE(NULLIF(TRIM(h.partner_id), ''), '__CASH_CUSTOMER__') ORDER BY total DESC")
    List<ReportRow> getSalesByCustomerLocalized(long from, long to, String cashLabel);

    // المبيعات حسب الصنف
    @Query("SELECT p.name as name, COALESCE(SUM((CASE WHEN h.type = 'SALES' THEN 1.0 ELSE -1.0 END) * COALESCE(d.quantity, 0.0) * CASE WHEN d.conversion_factor > 0 THEN d.conversion_factor ELSE 1.0 END), 0.0) as count, " +
            "COALESCE(SUM(CASE WHEN h.type = 'SALES' THEN COALESCE(d.total, 0.0) ELSE -COALESCE(d.total, 0.0) END), 0.0) as total " +
            "FROM invoice_details d " +
            "JOIN invoice_headers h ON d.invoice_id = h.id " +
            "JOIN products p ON d.product_id = p.id " +
            "WHERE h.type IN ('SALES', 'SALES_RETURN') AND h.status = 'POSTED' AND h.is_deleted = 0 AND h.date BETWEEN :from AND :to " +
            "GROUP BY p.id ORDER BY total DESC")
    List<ReportRow> getSalesByProduct(long from, long to);

    // ============================================================
    // 2. تقارير المشتريات (Purchase Reports)
    // ============================================================

    // المشتريات حسب المورد
    @Query("SELECT COALESCE(NULLIF(TRIM(p.name), ''), 'مورد نقدي') as name, COALESCE(SUM(CASE WHEN h.type = 'PURCHASE' THEN 1.0 ELSE 0.0 END), 0.0) as count, " +
            "COALESCE(SUM(CASE WHEN h.type = 'PURCHASE' THEN COALESCE(h.net_amount, 0.0) ELSE -COALESCE(h.net_amount, 0.0) END), 0.0) as total " +
            "FROM invoice_headers h LEFT JOIN partners p ON h.partner_id = p.id " +
            "WHERE h.type IN ('PURCHASE', 'PURCHASE_RETURN') AND h.status = 'POSTED' AND h.is_deleted = 0 AND h.date BETWEEN :from AND :to " +
            "GROUP BY COALESCE(NULLIF(TRIM(h.partner_id), ''), '__CASH_SUPPLIER__') ORDER BY total DESC")
    List<ReportRow> getPurchasesBySupplier(long from, long to);

    @Query("SELECT COALESCE(NULLIF(TRIM(p.name), ''), :cashLabel) as name, COALESCE(SUM(CASE WHEN h.type = 'PURCHASE' THEN 1.0 ELSE 0.0 END), 0.0) as count, " +
            "COALESCE(SUM(CASE WHEN h.type = 'PURCHASE' THEN COALESCE(h.net_amount, 0.0) ELSE -COALESCE(h.net_amount, 0.0) END), 0.0) as total " +
            "FROM invoice_headers h LEFT JOIN partners p ON h.partner_id = p.id " +
            "WHERE h.type IN ('PURCHASE', 'PURCHASE_RETURN') AND h.status = 'POSTED' AND h.is_deleted = 0 AND h.date BETWEEN :from AND :to " +
            "GROUP BY COALESCE(NULLIF(TRIM(h.partner_id), ''), '__CASH_SUPPLIER__') ORDER BY total DESC")
    List<ReportRow> getPurchasesBySupplierLocalized(long from, long to, String cashLabel);

    // المشتريات حسب الصنف
    @Query("SELECT p.name as name, COALESCE(SUM((CASE WHEN h.type = 'PURCHASE' THEN 1.0 ELSE -1.0 END) * COALESCE(d.quantity, 0.0) * CASE WHEN d.conversion_factor > 0 THEN d.conversion_factor ELSE 1.0 END), 0.0) as count, " +
            "COALESCE(SUM(CASE WHEN h.type = 'PURCHASE' THEN COALESCE(d.total, 0.0) ELSE -COALESCE(d.total, 0.0) END), 0.0) as total " +
            "FROM invoice_details d " +
            "JOIN invoice_headers h ON d.invoice_id = h.id " +
            "JOIN products p ON d.product_id = p.id " +
            "WHERE h.type IN ('PURCHASE', 'PURCHASE_RETURN') AND h.status = 'POSTED' AND h.is_deleted = 0 AND h.date BETWEEN :from AND :to " +
            "GROUP BY p.id ORDER BY total DESC")
    List<ReportRow> getPurchasesByProduct(long from, long to);

    // ============================================================
    // 3. تقارير المخزون (Inventory Reports)
    // ============================================================

    // تقييم المخزون (الكمية * التكلفة)
    @Query("SELECT p.name as name, COALESCE(SUM(s.quantity), 0.0) as count, (COALESCE(SUM(s.quantity), 0.0) * COALESCE(p.cost_price, 0.0)) as total " +
            "FROM stock_balances s JOIN products p ON s.product_id = p.id " +
            "WHERE p.is_deleted = 0 AND (p.type IS NULL OR p.type != 'SERVICE') " +
            "GROUP BY p.id HAVING COALESCE(SUM(s.quantity), 0.0) > 0 ORDER BY total DESC")
    List<ReportRow> getInventoryValuation();

    // النواقص (تحت حد الطلب)
    class LowStockRow extends ReportRow {
        public String alertUnit;
    }

    // Compare in base units, convert both columns only after summing all stores.
    @Query("SELECT p.name AS name, COALESCE(u.unit_name,p.unit_name,'') AS alertUnit, " +
            "ROUND(COALESCE(SUM(s.quantity),0.0)*1.0/COALESCE(u.conversion_factor,1),4) AS count, " +
            "ROUND(p.min_stock_alert*1.0/COALESCE(u.conversion_factor,1),4) AS total " +
            "FROM products p LEFT JOIN stock_balances s ON p.id = s.product_id " +
            "LEFT JOIN product_units u ON u.product_id=p.id AND u.id=p.min_stock_alert_unit_id " +
            "AND u.is_deleted=0 AND u.conversion_factor>0 AND TRIM(u.unit_name)<>'' " +
            "WHERE p.is_deleted = 0 AND p.is_active = 1 AND (p.type IS NULL OR p.type != 'SERVICE') " +
            "GROUP BY p.id HAVING (p.min_stock_alert > 0 AND COALESCE(SUM(s.quantity), 0.0) <= p.min_stock_alert) OR COALESCE(SUM(s.quantity), 0.0) < 0 " +
            "ORDER BY COALESCE(SUM(s.quantity), 0.0) ASC")
    List<LowStockRow> getLowStockItems();

    // ============================================================
    // 4. كشف الحساب (Account Statement) - تم التحديث لـ String UUID
    // ============================================================

    // جلب فواتير العميل/المورد (تحديث partnerId إلى String)
    @Query("SELECT * FROM invoice_headers WHERE partner_id = :partnerId AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :from AND :to")
    List<InvoiceHeader> getPartnerInvoices(String partnerId, long from, long to);

    // جلب سندات العميل/المورد (تحديث partnerId إلى String)
    // استخدام NOT EXISTS بدلاً من NOT IN لتفادي إرجاع صفر صفوف إذا احتوى journal_entries على reference_id = NULL
    @Query("SELECT * FROM vouchers WHERE partner_id = :partnerId AND is_deleted = 0 AND date BETWEEN :from AND :to " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entries je " +
            "WHERE je.reference_id = vouchers.id AND je.status = 'REVERSED' AND je.is_deleted = 0 " +
            "AND je.reference_type IN ('RECEIPT', 'PAYMENT'))")
    List<Voucher> getPartnerVouchers(String partnerId, long from, long to);

    // ============================================================
    // 5. الملخصات المالية (Dashboard & Summary Cards) - جديد
    // ============================================================

    // ملخص المبيعات (عدد وقيمة) لفترة محددة
    @Query("SELECT 'TOTAL_SALES' as name, COALESCE(SUM(CASE WHEN type = 'SALES' THEN 1.0 ELSE 0.0 END), 0.0) as count, " +
            "COALESCE(SUM(CASE WHEN type = 'SALES' THEN COALESCE(net_amount, 0.0) ELSE -COALESCE(net_amount, 0.0) END), 0.0) as total " +
            "FROM invoice_headers " +
            "WHERE type IN ('SALES', 'SALES_RETURN') AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :from AND :to")
    ReportRow getDailySalesSummary(long from, long to);

    // ملخص المشتريات (عدد وقيمة) لفترة محددة
    @Query("SELECT 'TOTAL_PURCHASES' as name, COALESCE(SUM(CASE WHEN type = 'PURCHASE' THEN 1.0 ELSE 0.0 END), 0.0) as count, " +
            "COALESCE(SUM(CASE WHEN type = 'PURCHASE' THEN COALESCE(net_amount, 0.0) ELSE -COALESCE(net_amount, 0.0) END), 0.0) as total " +
            "FROM invoice_headers " +
            "WHERE type IN ('PURCHASE', 'PURCHASE_RETURN') AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :from AND :to")
    ReportRow getDailyPurchasesSummary(long from, long to);


    // P3-4: إجمالي ضريبة نوع فاتورة داخل فترة — SUM من قاعدة البيانات (لا حد 2000 كما كانت القراءة بالقوائم)
    @Query("SELECT COALESCE(SUM(tax_amount), 0.0) FROM invoice_headers " +
            "WHERE type = :type AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :from AND :to")
    double sumTaxByTypeInRangeSync(String type, long from, long to);

    // P3-4: أرباح الأصناف = إيراد الصنف ناقص تكلفته (تكلفة السطر وإن غابت تُؤخذ من تكلفة الصنف)
    @Query("SELECT p.name as name, " +
            "COALESCE(SUM((CASE WHEN h.type = 'SALES' THEN 1.0 ELSE -1.0 END) * COALESCE(d.quantity, 0.0) * " +
            "CASE WHEN d.conversion_factor > 0 THEN d.conversion_factor ELSE 1.0 END), 0.0) as count, " +
            "COALESCE(SUM(CASE WHEN h.type = 'SALES' THEN " +
            "COALESCE(d.total, 0.0) - (COALESCE(NULLIF(d.cost_price, 0.0), p.cost_price * CASE WHEN d.conversion_factor > 0 THEN d.conversion_factor ELSE 1.0 END, 0.0) * COALESCE(d.quantity, 0.0)) " +
            "ELSE -(COALESCE(d.total, 0.0) - (COALESCE(NULLIF(d.cost_price, 0.0), p.cost_price * CASE WHEN d.conversion_factor > 0 THEN d.conversion_factor ELSE 1.0 END, 0.0) * COALESCE(d.quantity, 0.0))) END), 0.0) as total " +
            "FROM invoice_details d " +
            "JOIN invoice_headers h ON d.invoice_id = h.id " +
            "JOIN products p ON d.product_id = p.id " +
            "WHERE h.type IN ('SALES', 'SALES_RETURN') AND h.status = 'POSTED' AND h.is_deleted = 0 AND h.date BETWEEN :from AND :to " +
            "GROUP BY p.id " +
            "HAVING ABS(COALESCE(SUM(CASE WHEN h.type = 'SALES' THEN COALESCE(d.total, 0.0) ELSE -COALESCE(d.total, 0.0) END), 0.0)) > 0.005 " +
            "ORDER BY total DESC")
    List<ReportRow> getProductProfit(long from, long to);

    @Query("SELECT * FROM invoice_headers WHERE status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :from AND :to ORDER BY date DESC")
    List<InvoiceHeader> getAllPostedInvoicesInRange(long from, long to);

    @Query("SELECT * FROM vouchers WHERE is_deleted = 0 AND date BETWEEN :from AND :to " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entries je " +
            "WHERE je.reference_id = vouchers.id AND je.status = 'REVERSED' AND je.is_deleted = 0 " +
            "AND je.reference_type IN ('RECEIPT', 'PAYMENT')) " +
            "ORDER BY date DESC")
    List<Voucher> getAllActiveVouchersInRange(long from, long to);

    // --- كلاس مساعد لاستقبال البيانات التجميعية ---
    public static class ReportRow {
        public String name;  // الاسم (اسم العميل، الصنف، أو عنوان الملخص)
        public double count; // العدد أو الكمية
        public double total; // القيمة الإجمالية
    }
}