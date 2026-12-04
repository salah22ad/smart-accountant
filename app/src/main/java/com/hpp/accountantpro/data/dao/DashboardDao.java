package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Query;

@Dao
public interface DashboardDao {

    // إجمالي المبيعات (حالة POSTED)
    @Query("SELECT SUM(net_amount) FROM invoice_headers WHERE type = 'SALES' AND status = 'POSTED' AND date BETWEEN :start AND :end")
    LiveData<Double> getSalesTotal(long start, long end);

    // إجمالي المقبوضات (سندات قبض)
    @Query("SELECT SUM(amount) FROM vouchers WHERE type = 'RECEIPT' AND date BETWEEN :start AND :end")
    LiveData<Double> getCashInTotal(long start, long end);

    // الرصيد الحالي للصندوق
    @Query("SELECT (SELECT COALESCE(SUM(amount), 0) FROM vouchers WHERE type = 'RECEIPT') - " +
            "(SELECT COALESCE(SUM(amount), 0) FROM vouchers WHERE type = 'PAYMENT')")
    LiveData<Double> getCurrentCashBalance();

    // عدد الأصناف التي وصلت للحد الأدنى
    @Query("SELECT COUNT(*) FROM stock_balances sb JOIN products p ON sb.product_id = p.id WHERE sb.quantity <= p.min_stock_alert")
    LiveData<Integer> getLowStockCount();

    // عدد الفواتير في الفترة المحددة
    @Query("SELECT COUNT(*) FROM invoice_headers WHERE type = 'SALES' AND status = 'POSTED' AND date BETWEEN :start AND :end")
    LiveData<Integer> getInvoiceCount(long start, long end);

    // تقرير الأرباح والخسائر (النسخة المصححة والنهائية)
    @Query("SELECT " +
            "(SELECT COALESCE(SUM(net_amount), 0) FROM invoice_headers WHERE type = 'SALES' AND status = 'POSTED' AND date BETWEEN :start AND :end) as revenue, " +
            "(SELECT COALESCE(SUM(d.quantity * p.cost_price), 0) " +
            "FROM invoice_details d " +
            "JOIN invoice_headers h ON d.invoice_id = h.id " +
            "JOIN products p ON d.product_id = p.id " +
            "WHERE h.type = 'SALES' AND h.status = 'POSTED' AND h.date BETWEEN :start AND :end) as cost")
    LiveData<ProfitLossData> getProfitLoss(long start, long end);


    // --- الكلاس المساعد لاستقبال النتائج ---
    class ProfitLossData {
        public double revenue; // الإيرادات
        public double cost;    // التكلفة

        // صافي الربح
        public double netProfit() {
            return revenue - cost;
        }
    }
}