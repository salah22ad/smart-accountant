package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Query;

@Dao
public interface DashboardDao {

    @Query("SELECT COALESCE(SUM(net_amount), 0.0) FROM invoice_headers WHERE type = 'SALES' AND status = 'POSTED' AND date BETWEEN :start AND :end")
    LiveData<Double> getSalesTotal(long start, long end);

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM vouchers WHERE type = 'RECEIPT' AND date BETWEEN :start AND :end")
    LiveData<Double> getCashInTotal(long start, long end);

    @Query("SELECT (SELECT COALESCE(SUM(amount), 0.0) FROM vouchers WHERE type = 'RECEIPT') - " +
            "(SELECT COALESCE(SUM(amount), 0.0) FROM vouchers WHERE type = 'PAYMENT')")
    LiveData<Double> getCurrentCashBalance();

    @Query("SELECT COUNT(*) FROM stock_balances sb JOIN products p ON sb.product_id = p.id WHERE sb.quantity <= p.min_stock_alert")
    LiveData<Integer> getLowStockCount();

    @Query("SELECT COUNT(*) FROM invoice_headers WHERE type = 'SALES' AND status = 'POSTED' AND date BETWEEN :start AND :end")
    LiveData<Integer> getInvoiceCount(long start, long end);

    @Query("SELECT " +
            "(SELECT COALESCE(SUM(net_amount), 0.0) FROM invoice_headers WHERE type = 'SALES' AND status = 'POSTED' AND date BETWEEN :start AND :end) as revenue, " +
            "(SELECT COALESCE(SUM(d.quantity * p.cost_price), 0.0) " +
            "FROM invoice_details d " +
            "JOIN invoice_headers h ON d.invoice_id = h.id " +
            "JOIN products p ON d.product_id = p.id " +
            "WHERE h.type = 'SALES' AND h.status = 'POSTED' AND h.date BETWEEN :start AND :end) as cost")
    LiveData<ProfitLossData> getProfitLoss(long start, long end);

    class ProfitLossData {
        public double revenue;
        public double cost;

        public double netProfit() {
            return revenue - cost;
        }
    }
}
