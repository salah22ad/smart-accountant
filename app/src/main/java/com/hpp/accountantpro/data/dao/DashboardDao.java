package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Query;
import java.util.List;

@Dao
public interface DashboardDao {

    @Query("SELECT COALESCE(SUM(CASE WHEN type = 'SALES' THEN net_amount WHEN type = 'SALES_RETURN' THEN -net_amount ELSE 0.0 END), 0.0) " +
            "FROM invoice_headers WHERE type IN ('SALES', 'SALES_RETURN') AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :start AND :end")
    LiveData<Double> getSalesTotal(long start, long end);

    @Query("SELECT COALESCE(SUM(CASE WHEN type = 'SALES' THEN net_amount WHEN type = 'SALES_RETURN' THEN -net_amount ELSE 0.0 END), 0.0) " +
            "FROM invoice_headers WHERE type IN ('SALES', 'SALES_RETURN') AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :start AND :end")
    double getSalesTotalSync(long start, long end);

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM vouchers WHERE type = 'RECEIPT' AND is_deleted = 0 AND date BETWEEN :start AND :end " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entries je " +
            "WHERE je.reference_id = vouchers.id AND je.status = 'REVERSED' AND je.is_deleted = 0 " +
            "AND je.reference_type IN ('RECEIPT', 'PAYMENT'))")
    LiveData<Double> getCashInTotal(long start, long end);

    // G1-10: إجمالي السيولة يُحوَّل من عملة كل صندوق إلى العملة الأساسية بسعر صرف موجب
    @Query("SELECT COALESCE(SUM(b.balance * CASE WHEN c.is_base_currency = 1 THEN 1.0 WHEN c.exchange_rate > 0.0 THEN c.exchange_rate ELSE 1.0 END), 0.0) " +
            "FROM boxes b LEFT JOIN currencies c ON b.currency_id = c.id WHERE b.is_deleted = 0")
    LiveData<Double> getCurrentCashBalance();

    // توحيد مع ReportsDao: تجميع لكل صنف (GROUP BY) واستبعاد SERVICE والحذف المنطقي
    @Query("SELECT COUNT(*) FROM (SELECT p.id FROM products p " +
            "LEFT JOIN stock_balances sb ON p.id = sb.product_id " +
            "WHERE p.is_deleted = 0 AND p.is_active = 1 AND (p.type IS NULL OR p.type != 'SERVICE') " +
            "GROUP BY p.id HAVING (p.min_stock_alert > 0 AND COALESCE(SUM(sb.quantity), 0.0) <= p.min_stock_alert) OR COALESCE(SUM(sb.quantity), 0.0) < 0)")
    LiveData<Integer> getLowStockCount();

    @Query("SELECT COUNT(*) FROM products WHERE is_deleted = 0 AND is_active = 1 AND (type IS NULL OR type != 'SERVICE') " +
            "AND expiry_date IS NOT NULL AND expiry_date > 0 AND expiry_date <= :thresholdMillis " +
            "AND COALESCE((SELECT SUM(sb.quantity) FROM stock_balances sb WHERE sb.product_id = products.id), 0.0) > 0")
    LiveData<Integer> getExpiringProductsCount(long thresholdMillis);

    @Query("SELECT COUNT(*) FROM invoice_headers WHERE type = 'SALES' AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :start AND :end")
    LiveData<Integer> getInvoiceCount(long start, long end);

    @Query("SELECT COUNT(*) FROM invoice_headers WHERE type = 'SALES' AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :start AND :end")
    int getInvoiceCountSync(long start, long end);

    @Query("SELECT " +
            "(SELECT COALESCE(SUM(CASE WHEN type = 'SALES' THEN net_amount WHEN type = 'SALES_RETURN' THEN -net_amount ELSE 0.0 END), 0.0) " +
            "FROM invoice_headers WHERE type IN ('SALES', 'SALES_RETURN') AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :start AND :end) as revenue, " +
            "(SELECT COALESCE(SUM((CASE WHEN h.type = 'SALES' THEN 1.0 WHEN h.type = 'SALES_RETURN' THEN -1.0 ELSE 0.0 END) * d.quantity * " +
            "CASE WHEN d.cost_price > 0 THEN d.cost_price ELSE (p.cost_price * CASE WHEN d.conversion_factor > 0 THEN d.conversion_factor ELSE 1.0 END) END), 0.0) " +
            "FROM invoice_details d " +
            "INNER JOIN invoice_headers h ON d.invoice_id = h.id " +
            "INNER JOIN products p ON d.product_id = p.id " +
            "WHERE h.type IN ('SALES', 'SALES_RETURN') AND h.status = 'POSTED' AND h.is_deleted = 0 AND h.date BETWEEN :start AND :end) as cost")
    LiveData<ProfitLossData> getProfitLoss(long start, long end);

    @Query("SELECT " +
            "(SELECT COALESCE(SUM(CASE WHEN type = 'SALES' THEN net_amount WHEN type = 'SALES_RETURN' THEN -net_amount ELSE 0.0 END), 0.0) " +
            "FROM invoice_headers WHERE type IN ('SALES', 'SALES_RETURN') AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :start AND :end) as revenue, " +
            "(SELECT COALESCE(SUM((CASE WHEN h.type = 'SALES' THEN 1.0 WHEN h.type = 'SALES_RETURN' THEN -1.0 ELSE 0.0 END) * d.quantity * " +
            "CASE WHEN d.cost_price > 0 THEN d.cost_price ELSE (p.cost_price * CASE WHEN d.conversion_factor > 0 THEN d.conversion_factor ELSE 1.0 END) END), 0.0) " +
            "FROM invoice_details d " +
            "INNER JOIN invoice_headers h ON d.invoice_id = h.id " +
            "INNER JOIN products p ON d.product_id = p.id " +
            "WHERE h.type IN ('SALES', 'SALES_RETURN') AND h.status = 'POSTED' AND h.is_deleted = 0 AND h.date BETWEEN :start AND :end) as cost")
    ProfitLossData getProfitLossSync(long start, long end);

    @Query("SELECT h.date AS date, " +
            "CASE WHEN h.type = 'SALES_RETURN' THEN -h.net_amount ELSE h.net_amount END AS revenue, " +
            "(CASE WHEN h.type = 'SALES_RETURN' THEN -1.0 ELSE 1.0 END) * COALESCE((SELECT SUM(d.quantity * CASE WHEN d.cost_price > 0 THEN d.cost_price ELSE (p.cost_price * CASE WHEN d.conversion_factor > 0 THEN d.conversion_factor ELSE 1.0 END) END) " +
            "FROM invoice_details d INNER JOIN products p ON d.product_id = p.id WHERE d.invoice_id = h.id), 0.0) AS cost " +
            "FROM invoice_headers h " +
            "WHERE h.type IN ('SALES', 'SALES_RETURN') AND h.status = 'POSTED' AND h.is_deleted = 0 AND h.date BETWEEN :start AND :end " +
            "ORDER BY h.date ASC")
    List<InvoiceChartRow> getChartInvoicesSync(long start, long end);

    @Query("SELECT h.id AS id, h.invoice_number AS invoiceNumber, h.type AS type, h.status AS status, " +
            "COALESCE(h.date, h.created_at) AS date, h.net_amount AS netAmount, p.name AS partnerName " +
            "FROM invoice_headers h " +
            "LEFT JOIN partners p ON h.partner_id = p.id " +
            "WHERE h.status = 'POSTED' AND h.is_deleted = 0 " +
            "ORDER BY COALESCE(h.date, h.created_at) DESC LIMIT :limit")
    List<RecentInvoiceRow> getRecentInvoicesSync(int limit);

    @Query("SELECT v.id AS id, v.voucher_number AS voucherNumber, v.type AS type, " +
            "COALESCE(v.date, v.created_at) AS date, v.amount AS amount, v.description AS description, " +
            "p.name AS partnerName, a.name AS accountName " +
            "FROM vouchers v " +
            "LEFT JOIN partners p ON v.partner_id = p.id " +
            "LEFT JOIN accounts a ON v.account_id = a.id " +
            "WHERE v.is_deleted = 0 " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entries je " +
            "WHERE je.reference_id = v.id AND je.status = 'REVERSED' AND je.is_deleted = 0 " +
            "AND je.reference_type IN ('RECEIPT', 'PAYMENT')) " +
            "ORDER BY COALESCE(v.date, v.created_at) DESC LIMIT :limit")
    List<RecentVoucherRow> getRecentVouchersSync(int limit);

    @Query("SELECT h.id AS id, h.invoice_number AS invoiceNumber, h.type AS type, h.status AS status, " +
            "COALESCE(h.date, h.created_at) AS date, h.net_amount AS netAmount, p.name AS partnerName " +
            "FROM invoice_headers h " +
            "LEFT JOIN partners p ON h.partner_id = p.id " +
            "WHERE h.status = 'POSTED' AND h.is_deleted = 0 " +
            "AND h.user_id=:uid AND (:openOnly=0 OR h.shift_id IN (SELECT id FROM cash_shifts WHERE user_id=:uid AND status='OPEN')) " +
            "ORDER BY COALESCE(h.date, h.created_at) DESC LIMIT :limit")
    List<RecentInvoiceRow> getOwnRecentInvoicesSync(int limit,String uid,boolean openOnly);

    @Query("SELECT v.id AS id, v.voucher_number AS voucherNumber, v.type AS type, " +
            "COALESCE(v.date, v.created_at) AS date, v.amount AS amount, v.description AS description, " +
            "p.name AS partnerName, a.name AS accountName " +
            "FROM vouchers v " +
            "LEFT JOIN partners p ON v.partner_id = p.id " +
            "LEFT JOIN accounts a ON v.account_id = a.id " +
            "WHERE v.is_deleted = 0 " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entries je " +
            "WHERE je.reference_id = v.id AND je.status = 'REVERSED' AND je.is_deleted = 0 " +
            "AND je.reference_type IN ('RECEIPT', 'PAYMENT')) " +
            "AND v.user_id=:uid AND (:openOnly=0 OR v.shift_id IN (SELECT id FROM cash_shifts WHERE user_id=:uid AND status='OPEN')) " +
            "ORDER BY COALESCE(v.date, v.created_at) DESC LIMIT :limit")
    List<RecentVoucherRow> getOwnRecentVouchersSync(int limit,String uid,boolean openOnly);

    class StockActivity {
        public String name,document;
        public long atMs;
        public double amount;
    }

    @Query("SELECT p.name AS name,h.invoice_number AS document,m.movement_date AS atMs,m.quantity_in-m.quantity_out AS amount " +
            "FROM stock_movements m JOIN products p ON p.id=m.product_id LEFT JOIN invoice_headers h ON h.id=m.reference_id " +
            "WHERE m.user_id=:uid AND m.is_deleted=0 AND (:store IS NULL OR m.store_id=:store) " +
            "AND (:openOnly=0 OR m.shift_id IN (SELECT id FROM cash_shifts WHERE user_id=:uid AND status='OPEN')) " +
            "ORDER BY m.movement_date DESC,m.created_at DESC LIMIT :limit")
    List<StockActivity> recentStock(String uid,String store,boolean openOnly,int limit);


    @Query("SELECT COALESCE(SUM(paid_amount), 0.0) FROM invoice_headers WHERE type = 'SALES' AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :start AND :end")
    double getShiftSalesCashSync(long start, long end);

    @Query("SELECT COALESCE(SUM(remaining_amount), 0.0) FROM invoice_headers WHERE type = 'SALES' AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :start AND :end")
    double getShiftSalesCreditSync(long start, long end);

    @Query("SELECT COALESCE(SUM(net_amount), 0.0) FROM invoice_headers WHERE type = 'SALES_RETURN' AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :start AND :end")
    double getShiftSalesReturnsSync(long start, long end);

    @Query("SELECT COUNT(*) FROM invoice_headers WHERE type = 'SALES_RETURN' AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :start AND :end")
    int getShiftReturnCountSync(long start, long end);

    @Query("SELECT COALESCE(SUM(net_amount), 0.0) FROM invoice_headers WHERE type = 'PURCHASE' AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :start AND :end")
    double getShiftPurchasesSync(long start, long end);

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM vouchers WHERE type = 'RECEIPT' AND is_deleted = 0 AND date BETWEEN :start AND :end " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entries je " +
            "WHERE je.reference_id = vouchers.id AND je.status = 'REVERSED' AND je.is_deleted = 0 " +
            "AND je.reference_type IN ('RECEIPT', 'PAYMENT'))")
    double getShiftReceiptsSync(long start, long end);

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM vouchers WHERE type = 'PAYMENT' AND is_deleted = 0 AND date BETWEEN :start AND :end " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entries je " +
            "WHERE je.reference_id = vouchers.id AND je.status = 'REVERSED' AND je.is_deleted = 0 " +
            "AND je.reference_type IN ('RECEIPT', 'PAYMENT'))")
    double getShiftPaymentsSync(long start, long end);

    class ProfitLossData {
        public double revenue;
        public double cost;

        public double netProfit() {
            return revenue - cost;
        }
    }

    @Query("SELECT date, CASE WHEN type=:invoice THEN net_amount ELSE 0 END AS revenue, " +
            "CASE WHEN type=:refund THEN net_amount ELSE 0 END AS cost FROM invoice_headers " +
            "WHERE user_id=:uid AND type IN (:invoice,:refund) AND status='POSTED' AND is_deleted=0 AND date BETWEEN :start AND :end " +
            "AND (:openOnly=0 OR shift_id=(SELECT id FROM cash_shifts WHERE user_id=:uid AND status='OPEN' ORDER BY opened_at DESC LIMIT 1))")
    List<InvoiceChartRow> ownDocuments(String uid, String invoice, String refund, long start, long end, boolean openOnly);

    @Query("SELECT movement_date AS date, CASE WHEN quantity_in>0 THEN 1 ELSE 0 END AS revenue, " +
            "CASE WHEN quantity_out>0 THEN 1 ELSE 0 END AS cost FROM stock_movements " +
            "WHERE user_id=:uid AND (:store IS NULL OR store_id=:store) AND is_deleted=0 AND movement_date BETWEEN :start AND :end " +
            "AND (:openOnly=0 OR shift_id=(SELECT id FROM cash_shifts WHERE user_id=:uid AND status='OPEN' ORDER BY opened_at DESC LIMIT 1))")
    List<InvoiceChartRow> ownStock(String uid, String store, long start, long end, boolean openOnly);

    default List<InvoiceChartRow> personalRows(com.hpp.accountantpro.data.entities.User user, long start, long end) {
        return personalRows(user,start,end,false);
    }

    default List<InvoiceChartRow> personalRows(com.hpp.accountantpro.data.entities.User user, long start, long end, boolean openOnly) {
        if (!com.hpp.accountantpro.utils.StaffReports.allowed(user)) return java.util.Collections.emptyList();
        switch (com.hpp.accountantpro.utils.StaffReports.category(user)) {
            case 1: return ownDocuments(user.id, "SALES", "SALES_RETURN", start, end, openOnly);
            case 2: return ownDocuments(user.id, "PURCHASE", "PURCHASE_RETURN", start, end, openOnly);
            case 3: return ownStock(user.id, user.defaultStoreId == null || user.defaultStoreId.trim().isEmpty()
                    ? null : user.defaultStoreId, start, end, openOnly);
            default: return java.util.Collections.emptyList();
        }
    }

    class InvoiceChartRow {
        public long date;
        public double revenue;
        public double cost;
    }

    class RecentInvoiceRow {
        public String id;
        public String invoiceNumber;
        public String type;
        public String status;
        public long date;
        public double netAmount;
        public String partnerName;
    }

    class RecentVoucherRow {
        public String id;
        public String voucherNumber;
        public String type;
        public long date;
        public double amount;
        public String description;
        public String partnerName;
        public String accountName;
    }

    // P1-7: استعلامات Z-Report مفلترة بالصندوق المختار
    @Query("SELECT COALESCE(SUM(CASE WHEN type = 'SALES' THEN net_amount WHEN type = 'SALES_RETURN' THEN -net_amount ELSE 0.0 END), 0.0) " +
            "FROM invoice_headers WHERE type IN ('SALES','SALES_RETURN') AND status = 'POSTED' AND is_deleted = 0 " +
            "AND date BETWEEN :start AND :end AND box_id = :boxId")
    double getSalesTotalByBoxSync(long start, long end, String boxId);

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM vouchers WHERE type = 'RECEIPT' AND is_deleted = 0 " +
            "AND date BETWEEN :start AND :end AND box_id = :boxId " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entries je " +
            "WHERE je.reference_id = vouchers.id AND je.status = 'REVERSED' AND je.is_deleted = 0 " +
            "AND je.reference_type IN ('RECEIPT', 'PAYMENT'))")
    double getReceiptsTotalByBoxSync(long start, long end, String boxId);

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM vouchers WHERE type = 'PAYMENT' AND is_deleted = 0 " +
            "AND date BETWEEN :start AND :end AND box_id = :boxId " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entries je " +
            "WHERE je.reference_id = vouchers.id AND je.status = 'REVERSED' AND je.is_deleted = 0 " +
            "AND je.reference_type IN ('RECEIPT', 'PAYMENT'))")
    double getPaymentsTotalByBoxSync(long start, long end, String boxId);
}
