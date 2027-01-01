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

    @Query("SELECT COALESCE(SUM(b.balance * CASE WHEN c.is_base_currency = 1 THEN 1.0 WHEN c.exchange_rate > 0.0 THEN c.exchange_rate ELSE 1.0 END), 0.0) " +
            "FROM boxes b LEFT JOIN currencies c ON b.currency_id = c.id WHERE b.is_deleted = 0")
    double forecastCash();

    // توحيد مع ReportsDao: تجميع لكل صنف (GROUP BY) واستبعاد SERVICE والحذف المنطقي
    @Query("SELECT COUNT(*) FROM (SELECT p.id FROM products p " +
            "LEFT JOIN stock_balances sb ON p.id = sb.product_id " +
            "WHERE p.is_deleted = 0 AND p.is_active = 1 AND (p.type IS NULL OR p.type != 'SERVICE') " +
            "GROUP BY p.id HAVING (p.min_stock_alert > 0 AND COALESCE(SUM(sb.quantity), 0.0) <= p.min_stock_alert) OR COALESCE(SUM(sb.quantity), 0.0) < 0)")
    LiveData<Integer> getLowStockCount();

    class ExpiryRow {
        public String productId;
        public String storeId;
        public long expiry;
        public Integer warningDays;
    }

    // Count only positive lots. Product expiry covers the remaining unassigned balance.
    String EXPIRY_ROWS = "WITH batches AS (" +
            " SELECT product_id,store_id,lot_expiry,ROUND(SUM(quantity_in-quantity_out),4) qty" +
            " FROM stock_movements WHERE is_deleted=0 AND lot_code<>'' AND lot_expiry<>''" +
            " AND (:scope IS NULL OR store_id=:scope)" +
            " GROUP BY product_id,store_id,lot_code,lot_expiry HAVING qty>0)," +
            " tracked AS (SELECT product_id,store_id,SUM(qty) qty," +
            " MIN(CAST(strftime('%s',lot_expiry) AS INTEGER)*1000) soon FROM batches GROUP BY product_id,store_id)" +
            " SELECT p.id productId,s.store_id storeId,p.expiry_warning_days warningDays,CASE WHEN s.quantity>COALESCE(t.qty,0)+0.000001" +
            " AND p.expiry_date>0 AND (t.soon IS NULL OR p.expiry_date<t.soon) THEN p.expiry_date ELSE t.soon END expiry" +
            " FROM products p JOIN stock_balances s ON s.product_id=p.id" +
            " JOIN stores w ON w.id=s.store_id AND w.is_deleted=0" +
            " LEFT JOIN tracked t ON t.product_id=s.product_id AND t.store_id=s.store_id" +
            " WHERE p.is_deleted=0 AND p.is_active=1 AND COALESCE(p.type,'')<>'SERVICE' AND s.quantity>0" +
            " AND (:scope IS NULL OR s.store_id=:scope)";
    String EXPIRY_FROM=" FROM ("+EXPIRY_ROWS+") WHERE expiry>0 AND expiry<=:thresholdMillis + CASE WHEN warningDays BETWEEN 1 AND 365 THEN (warningDays-:defaultDays)*86400000 ELSE 0 END";

    String EXPIRY_COUNT="SELECT COUNT(DISTINCT productId)"+EXPIRY_FROM;
    String EXPIRY_ALERT="SELECT *"+EXPIRY_FROM+" ORDER BY productId,storeId,expiry";
    @Query(EXPIRY_ALERT)
    LiveData<List<ExpiryRow>> expiryAlerts(long thresholdMillis,String scope,int defaultDays);
    @Query(EXPIRY_ALERT)
    List<ExpiryRow> alertsSync(long thresholdMillis,String scope,int defaultDays);
    @Query(EXPIRY_COUNT)
    LiveData<Integer> getExpiringProductsCount(long thresholdMillis,String scope,int defaultDays);
    @Query(EXPIRY_COUNT)
    int expiryCountSync(long thresholdMillis,String scope,int defaultDays);
    @Query("SELECT * FROM ("+EXPIRY_ROWS+") WHERE expiry>0")
    List<ExpiryRow> expiryRows(String scope);

    @Query("SELECT COUNT(*) FROM invoice_headers WHERE type = 'SALES' AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :start AND :end")
    LiveData<Integer> getInvoiceCount(long start, long end);

    @Query("SELECT COUNT(*) FROM invoice_headers WHERE type = 'SALES' AND status = 'POSTED' AND is_deleted = 0 AND date BETWEEN :start AND :end")
    int getInvoiceCountSync(long start, long end);

    class Ranking {
        public String label;
        public double amount;
    }
    @Query("SELECT p.name label,SUM(CASE WHEN h.type='SALES' THEN 1 ELSE -1 END*d.quantity*CASE WHEN d.conversion_factor>0 THEN d.conversion_factor ELSE 1 END) amount " +
            "FROM invoice_headers h JOIN invoice_details d ON d.invoice_id=h.id JOIN products p ON p.id=d.product_id " +
            "WHERE h.type IN ('SALES','SALES_RETURN') AND h.status='POSTED' AND h.is_deleted=0 AND d.is_deleted=0 AND h.date BETWEEN :start AND :end " +
            "GROUP BY p.id HAVING amount>0 ORDER BY amount DESC,p.id LIMIT 10")
    List<Ranking> topProducts(long start,long end);
    @Query("SELECT p.name label,SUM(CASE WHEN h.type='SALES' THEN 1 ELSE -1 END*d.quantity*CASE WHEN d.conversion_factor>0 THEN d.conversion_factor ELSE 1 END) amount " +
            "FROM invoice_headers h JOIN invoice_details d ON d.invoice_id=h.id JOIN products p ON p.id=d.product_id " +
            "WHERE h.type IN ('SALES','SALES_RETURN') AND h.status='POSTED' AND h.is_deleted=0 AND d.is_deleted=0 AND h.date BETWEEN :start AND :end " +
            "GROUP BY p.id HAVING amount>0 ORDER BY amount DESC,p.id")
    List<Ranking> productRanking(long start,long end);
    @Query("SELECT u.full_name label,SUM(CASE WHEN h.type='SALES' THEN h.net_amount ELSE -h.net_amount END) amount " +
            "FROM invoice_headers h JOIN users u ON u.id=h.user_id WHERE h.type IN ('SALES','SALES_RETURN') AND h.status='POSTED' " +
            "AND h.is_deleted=0 AND h.date BETWEEN :start AND :end GROUP BY u.id ORDER BY amount DESC,u.id LIMIT 10")
    List<Ranking> topStaff(long start,long end);
    @Query("SELECT u.full_name label,SUM(CASE WHEN h.type='SALES' THEN h.net_amount ELSE -h.net_amount END) amount " +
            "FROM invoice_headers h JOIN users u ON u.id=h.user_id WHERE h.type IN ('SALES','SALES_RETURN') AND h.status='POSTED' " +
            "AND h.is_deleted=0 AND h.date BETWEEN :start AND :end GROUP BY u.id ORDER BY amount DESC,u.id")
    List<Ranking> staffRanking(long start,long end);

    String LEDGER = " FROM journal_entry_lines l JOIN journal_entries e ON e.id=l.journal_entry_id " +
            "JOIN accounts a ON a.id=l.account_id WHERE e.status IN ('POSTED','REVERSED') AND e.is_deleted=0 AND l.is_deleted=0 " +
            "AND COALESCE(e.reference_type,'')!='YEAR_CLOSING' AND a.type IN ('REVENUE','EXPENSE') AND e.entry_date BETWEEN :start AND :end ";
    class LiquidAccount {
        public String id,code,name;
        public double balance;
    }

    @Query("SELECT a.id,a.code,a.name,ROUND(SUM(CASE WHEN a.code LIKE '11%' THEN l.debit-l.credit " +
            "ELSE l.credit-l.debit END),2) balance FROM journal_entries e JOIN journal_entry_lines l ON e.id=l.journal_entry_id " +
            "JOIN accounts a ON a.id=l.account_id WHERE e.status IN ('POSTED','REVERSED') AND e.is_deleted=0 " +
            "AND l.is_deleted=0 AND e.entry_date<=:end AND (a.code LIKE '11%' OR a.code LIKE '21%') " +
            "GROUP BY a.id,a.code,a.name HAVING balance<>0 ORDER BY a.code")
    List<LiquidAccount> liquidity(long end);

    class CustomerContribution {
        public String id,number,customer,name;
        public double sales;
        public Double profit;
    }

    @Query("WITH costs AS (SELECT reference_id id,reference_type kind,CASE WHEN COUNT(*)=1 AND MIN(total_debit)=MIN(total_credit) " +
            "AND MIN(total_debit)>0 THEN MIN(total_debit) END cost FROM journal_entries " +
            "WHERE status='POSTED' AND is_deleted=0 AND reference_type IN ('COGS','COGS_RETURN') GROUP BY reference_id,reference_type), " +
            "sales AS (SELECT h.id,h.invoice_number number,COALESCE(NULLIF(o.partner_id,''),NULLIF(h.partner_id,''),'') customer, " +
            "CASE WHEN h.type='SALES' THEN 1 ELSE -1 END sign,h.net_amount-COALESCE(h.tax_amount,0) value,c.cost " +
            "FROM invoice_headers h LEFT JOIN invoice_headers o ON o.id=h.reference_invoice_id AND h.type='SALES_RETURN' AND o.type='SALES' " +
            "LEFT JOIN costs c ON c.id=h.id AND c.kind=CASE WHEN h.type='SALES' THEN 'COGS' ELSE 'COGS_RETURN' END " +
            "WHERE h.is_deleted=0 AND h.status='POSTED' AND h.type IN ('SALES','SALES_RETURN') AND h.date BETWEEN :start AND :end) " +
            "SELECT s.id,s.number,s.customer,p.name,s.sign*s.value sales,s.sign*(s.value-s.cost) profit FROM sales s " +
            "LEFT JOIN partners p ON p.id=s.customer ORDER BY p.name,s.customer,s.number")
    List<CustomerContribution> customerContributions(long start,long end);

    class CollectionTime {
        public String id,number,receipt;
        public long issued,paid;
        public double amount;
    }

    @Query("SELECT h.id,h.invoice_number number,v.voucher_number receipt,h.date issued,v.date paid,v.amount " +
            "FROM vouchers v JOIN invoice_headers h ON h.id=v.invoice_id " +
            "WHERE v.type='RECEIPT' AND v.is_deleted=0 AND v.amount>0 AND v.date BETWEEN :start AND :end AND v.date>=h.date " +
            "AND h.type='SALES' AND h.status='POSTED' AND h.is_deleted=0 AND COALESCE(h.partner_id,'')<>'' " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entries j WHERE j.reference_type='RECEIPT' AND j.reference_id=v.id AND j.status='REVERSED' AND j.is_deleted=0) " +
            "ORDER BY v.date DESC,v.id")
    List<CollectionTime> collectionTimes(long start,long end);

    class SalesDocument {
        public String id;
        public String number,kind;
        public long posted;
        public double value;
    }
    @Query("SELECT invoice_number number,type kind,date posted,net_amount-COALESCE(tax_amount,0) value,id " +
            "FROM invoice_headers WHERE type IN ('SALES','SALES_RETURN') AND status='POSTED' AND is_deleted=0 " +
            "AND date BETWEEN :start AND :end ORDER BY date DESC,id")
    List<SalesDocument> salesDocuments(long start,long end);

    class CenterEntry {
        public String id,number,label,sourceId,kind,ref;
        public long posted,revenue,expense;
    }
    String CENTER_SELECT = "SELECT e.id,e.entry_number number,e.description label,e.entry_date posted," +
            "COALESCE(o.id,e.id) sourceId,CASE WHEN o.id IS NULL THEN e.reference_type ELSE o.reference_type END kind," +
            "CASE WHEN o.id IS NULL THEN e.reference_id ELSE o.reference_id END ref," +
            "CAST(ROUND(SUM(CASE WHEN a.type='REVENUE' THEN l.credit-l.debit ELSE 0 END)*100) AS INTEGER) revenue," +
            "CAST(ROUND(SUM(CASE WHEN a.type='EXPENSE' THEN l.debit-l.credit ELSE 0 END)*100) AS INTEGER) expense " +
            "FROM journal_entry_lines l JOIN journal_entries e ON e.id=l.journal_entry_id " +
            "LEFT JOIN journal_entries o ON e.reference_type='REVERSAL' AND o.id=e.reference_id " +
            "JOIN accounts a ON a.id=l.account_id WHERE e.status IN ('POSTED','REVERSED') AND e.is_deleted=0 AND l.is_deleted=0 " +
            "AND COALESCE(e.reference_type,'')!='YEAR_CLOSING' AND a.type IN ('REVENUE','EXPENSE') AND e.entry_date BETWEEN :start AND :end " +
            "GROUP BY e.id ORDER BY e.entry_date DESC,e.id";
    @Query(CENTER_SELECT)
    List<CenterEntry> centerEntries(long start,long end);

    class ProfitChange {
        public String accountId, code, label;
        public double prior, recent;
    }

    String PROFIT_CHANGE = "SELECT a.id accountId,a.code code,a.name label," +
            "ROUND(SUM(CASE WHEN e.entry_date<:split THEN l.credit-l.debit ELSE 0 END),2) prior," +
            "ROUND(SUM(CASE WHEN e.entry_date>=:split THEN l.credit-l.debit ELSE 0 END),2) recent ";
    @Query(PROFIT_CHANGE + LEDGER + " GROUP BY a.id ORDER BY ABS(recent-prior) DESC,a.code")
    List<ProfitChange> profitChange(long start,long split,long end);

    class PriceVolume {
        public double beforeQty,afterQty,beforeAmount,afterAmount;
    }
    @Query("SELECT SUM(CASE WHEN h.date<:split THEN d.quantity*d.conversion_factor ELSE 0 END) beforeQty," +
            "SUM(CASE WHEN h.date>=:split THEN d.quantity*d.conversion_factor ELSE 0 END) afterQty," +
            "SUM(CASE WHEN h.date<:split THEN d.total ELSE 0 END) beforeAmount," +
            "SUM(CASE WHEN h.date>=:split THEN d.total ELSE 0 END) afterAmount " +
            "FROM invoice_headers h JOIN invoice_details d ON d.invoice_id=h.id WHERE h.date BETWEEN :start AND :end " +
            "AND h.type='SALES' AND h.status='POSTED' AND h.is_deleted=0 AND d.is_deleted=0 AND d.quantity>0 " +
            "AND d.conversion_factor>0 AND COALESCE(d.product_id,'')<>'' GROUP BY d.product_id")
    List<PriceVolume> priceVolume(long start,long split,long end);

    class ProfitSource {
        public String id;
        public String number,label;
        public long posted;
        public double amount;
    }
    @Query("SELECT e.entry_number number,e.description label,e.entry_date posted,ROUND(SUM(l.credit-l.debit),2) amount,e.id "
            + LEDGER + " AND a.id=:account GROUP BY e.id ORDER BY e.entry_date DESC,e.id")
    List<ProfitSource> profitSources(long start,long end,String account);

    String INCOME = "SELECT COALESCE(SUM(CASE WHEN a.type='REVENUE' THEN l.credit-l.debit ELSE 0 END),0) revenue, " +
            "COALESCE(SUM(CASE WHEN a.type='EXPENSE' THEN l.debit-l.credit ELSE 0 END),0) cost " + LEDGER;
    @Query(INCOME)
    LiveData<ProfitLossData> getProfitLoss(long start, long end);
    @Query(INCOME)
    ProfitLossData getProfitLossSync(long start, long end);

    @Query("SELECT COALESCE(SUM(CASE WHEN type='PURCHASE' THEN net_amount ELSE -net_amount END),0) FROM invoice_headers " +
            "WHERE type IN ('PURCHASE','PURCHASE_RETURN') AND status='POSTED' AND is_deleted=0 AND date BETWEEN :start AND :end")
    double purchases(long start,long end);
    @Query("SELECT COALESCE(SUM(l.debit-l.credit),0) " + LEDGER + "AND a.type='EXPENSE' AND a.code NOT LIKE '5101%'")
    double expenses(long start,long end);
    @Query("SELECT COALESCE(SUM(s.quantity*p.cost_price),0) FROM stock_balances s JOIN products p ON p.id=s.product_id WHERE p.is_deleted=0")
    double stockValue();
    @Query("SELECT COALESCE(SUM(-variance),0) FROM cash_shifts WHERE status='PENDING_HANDOVER' AND variance<0")
    double shortages();
    @Query("SELECT h.date AS date, CASE WHEN h.type='SALES_RETURN' THEN -h.net_amount ELSE h.net_amount END AS revenue, 0.0 AS cost, 0.0 AS profit " +
            "FROM invoice_headers h WHERE h.type IN ('SALES','SALES_RETURN') AND h.status='POSTED' AND h.is_deleted=0 AND h.date BETWEEN :start AND :end " +
            "UNION ALL SELECT e.entry_date,0.0,0.0,SUM(l.credit-l.debit) " + LEDGER + "GROUP BY e.entry_date ORDER BY 1")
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

    @Query("SELECT 0.0 AS profit, date, CASE WHEN type=:invoice THEN net_amount ELSE 0 END AS revenue, " +
            "CASE WHEN type=:refund THEN net_amount ELSE 0 END AS cost FROM invoice_headers " +
            "WHERE user_id=:uid AND type IN (:invoice,:refund) AND status='POSTED' AND is_deleted=0 AND date BETWEEN :start AND :end " +
            "AND (:openOnly=0 OR shift_id=(SELECT id FROM cash_shifts WHERE user_id=:uid AND status='OPEN' ORDER BY opened_at DESC LIMIT 1))")
    List<InvoiceChartRow> ownDocuments(String uid, String invoice, String refund, long start, long end, boolean openOnly);

    @Query("SELECT 0.0 AS profit, movement_date AS date, CASE WHEN quantity_in>0 THEN 1 ELSE 0 END AS revenue, " +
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
        @androidx.room.ColumnInfo(defaultValue="0") public double profit;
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
