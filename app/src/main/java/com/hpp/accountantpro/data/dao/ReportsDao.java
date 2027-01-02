package com.hpp.accountantpro.data.dao;

import androidx.room.Dao;
import androidx.room.Query;

import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Voucher;

import java.util.List;

@Dao
public interface ReportsDao {
    @Query("SELECT COUNT(*) FROM (SELECT e.id FROM journal_entries e LEFT JOIN journal_entry_lines l " +
            "ON l.journal_entry_id=e.id AND l.is_deleted=0 WHERE e.is_deleted=0 AND e.status IN ('POSTED','REVERSED') " +
            "AND e.entry_date>=:start AND e.entry_date<:end GROUP BY e.id " +
            "HAVING COUNT(l.id)<2 OR ROUND(SUM(l.debit-l.credit),2)<>0)")
    int annualGaps(long start,long end);

    class Finding {
        public String label, target;
        public Double recorded, expected;
    }

    @Query("SELECT COUNT(*) FROM invoice_details d JOIN invoice_headers h ON h.id=d.invoice_id " +
            "JOIN products p ON p.id=d.product_id WHERE h.type='PURCHASE' AND h.status='POSTED' " +
            "AND h.is_deleted=0 AND d.is_deleted=0 AND COALESCE(p.type,'')<>'SERVICE' " +
            "AND (d.lot_code IS NULL OR d.lot_expiry IS NULL) AND (:storeId IS NULL OR d.store_id=:storeId)")
    long unknownLots(String storeId);

    class BankLine {
        public String number;
        public long day;
        public double amount;
    }

    @Query("SELECT e.entry_number number,e.entry_date day,l.debit-l.credit amount FROM journal_entries e " +
            "JOIN journal_entry_lines l ON l.journal_entry_id=e.id JOIN accounts a ON a.id=l.account_id " +
            "WHERE a.id=:account AND a.code LIKE '1102%' AND a.is_leaf=1 AND a.is_deleted=0 AND a.is_active=1 " +
            "AND e.is_deleted=0 AND l.is_deleted=0 AND e.status IN ('POSTED','REVERSED') " +
            "AND e.entry_date>=:start AND e.entry_date<:end AND l.debit<>l.credit ORDER BY e.entry_date,e.id,l.id")
    List<BankLine> bankLines(String account,long start,long end);

    class BatchMovement {
        public String invoiceId,number,kind;
        public double quantity;
        public long day;
    }

    @Query("SELECT h.id invoiceId,h.invoice_number number,m.movement_type kind,m.quantity_in-m.quantity_out quantity,m.movement_date day " +
            "FROM stock_movements m LEFT JOIN invoice_headers h ON h.id=m.reference_id AND h.is_deleted=0 " +
            "AND h.status='POSTED' AND h.type=m.reference_type WHERE m.product_id=:product AND m.store_id=:store " +
            "AND m.lot_code=:code AND m.lot_expiry=:expiry AND m.is_deleted=0 ORDER BY m.movement_date DESC,m.id")
    List<BatchMovement> batchMovements(String product,String store,String code,String expiry);

    class ReceiptLot {
        public String name,code,expiry,store,number,unit,barcode,invoiceId,storeId,productId;
        public Integer warningDays;
        public double quantity;
    }

    @Query("SELECT p.name name,p.barcode barcode,d.lot_code code,d.lot_expiry expiry,s.name store,h.invoice_number number,h.id invoiceId,s.id storeId,p.id productId," +
            "p.expiry_warning_days warningDays,d.quantity quantity,COALESCE(d.unit_name,p.unit_name) unit FROM invoice_details d " +
            "JOIN invoice_headers h ON h.id=d.invoice_id JOIN products p ON p.id=d.product_id JOIN stores s ON s.id=d.store_id " +
            "WHERE d.is_deleted=0 AND h.is_deleted=0 AND h.status='POSTED' AND h.type='PURCHASE' AND d.lot_code IS NOT NULL " +
            "AND d.lot_expiry IS NOT NULL AND (:storeId IS NULL OR d.store_id=:storeId) ORDER BY d.lot_expiry,p.name,h.date,d.id")
    List<ReceiptLot> receiptLots(String storeId);

    @Query("SELECT p.name name,p.barcode barcode,m.lot_code code,m.lot_expiry expiry,s.name store," +
            "NULL AS number,SUM(m.quantity_in-m.quantity_out) quantity,p.unit_name unit,p.expiry_warning_days warningDays,NULL invoiceId,s.id storeId,p.id productId " +
            "FROM stock_movements m JOIN products p ON p.id=m.product_id JOIN stores s ON s.id=m.store_id " +
            "JOIN stock_balances b ON b.product_id=p.id AND b.store_id=s.id AND b.quantity>0 " +
            "WHERE m.is_deleted=0 AND m.lot_code<>'' AND m.lot_expiry<>'' AND (:storeId IS NULL OR m.store_id=:storeId) " +
            "GROUP BY m.product_id,m.store_id,m.lot_code,m.lot_expiry HAVING SUM(m.quantity_in-m.quantity_out)>0.0000001 " +
            "ORDER BY m.lot_expiry,p.name,s.name,m.lot_code")
    List<ReceiptLot> remainingLots(String storeId);

    class Match {
        public String kind,target,label,detail;
        public Double amount;
    }

    @Query("WITH catalog AS (" +
            "SELECT 'invoice' kind,id target,invoice_number label,type detail,net_amount amount FROM invoice_headers " +
            "WHERE is_deleted=0 AND status='POSTED' AND type IN ('SALES','PURCHASE','SALES_RETURN','PURCHASE_RETURN') " +
            "UNION ALL SELECT 'journal',id,entry_number,description,total_debit FROM journal_entries WHERE is_deleted=0 AND status='POSTED' " +
            "UNION ALL SELECT 'voucher',id,voucher_number,description,amount FROM vouchers WHERE is_deleted=0 " +
            "UNION ALL SELECT 'account',id,name,code,NULL FROM accounts WHERE is_deleted=0 AND is_leaf=1 " +
            "UNION ALL SELECT 'partner',account_id,name,COALESCE(phone,'')||' '||COALESCE(business_name,''),NULL FROM partners WHERE is_deleted=0 " +
            "UNION ALL SELECT 'product',id,name,barcode,NULL FROM products WHERE is_deleted=0) " +
            "SELECT * FROM catalog WHERE length(:term)>=2 AND (instr(lower(label),:term)>0 OR instr(lower(detail),:term)>0 " +
            "OR instr(CAST(amount AS TEXT),:term)>0) ORDER BY CASE WHEN lower(label)=:term OR lower(detail)=:term THEN 0 ELSE 1 END,kind,label,target LIMIT 101")
    List<Match> searchCatalog(String term);

    class CommissionBase {
        public String seller, name;
        public double sales, refunds;
        public Double grossProfit;
        public String employee;
    }

    @Query("WITH costs AS (SELECT reference_id, reference_type, CASE WHEN COUNT(*)=1 AND MIN(total_debit)>0 " +
            "AND MIN(total_debit)=MIN(total_credit) THEN MIN(total_debit) END cost FROM journal_entries " +
            "WHERE status='POSTED' AND is_deleted=0 AND reference_type IN ('COGS','COGS_RETURN') GROUP BY reference_id,reference_type), " +
            "activity AS (SELECT c.cost,CASE WHEN h.type='SALES' THEN h.user_id ELSE original.user_id END seller, " +
            "h.type kind,h.net_amount-COALESCE(h.tax_amount,0) amount FROM invoice_headers h " +
            "LEFT JOIN costs c ON c.reference_id=h.id AND c.reference_type=CASE WHEN h.type='SALES' THEN 'COGS' ELSE 'COGS_RETURN' END " +
            "LEFT JOIN invoice_headers original ON original.id=h.reference_invoice_id AND original.type='SALES' " +
            "AND original.status='POSTED' AND original.is_deleted=0 " +
            "WHERE h.status='POSTED' AND h.is_deleted=0 AND h.type IN ('SALES','SALES_RETURN') AND h.date>=:start AND h.date<:end " +
            "UNION ALL SELECT 0,h.user_id,'CASH',0 FROM vouchers v JOIN invoice_headers h ON h.id=v.invoice_id " +
            "WHERE v.type='RECEIPT' AND v.date>=:start AND v.date<:end AND v.is_deleted=0 AND h.type='SALES' AND h.status='POSTED' AND h.is_deleted=0) " +
            "SELECT a.seller,u.full_name name,ROUND(SUM(CASE WHEN kind='SALES' THEN amount ELSE 0 END),2) sales," +
            "ROUND(SUM(CASE WHEN kind='SALES_RETURN' THEN amount ELSE 0 END),2) refunds, " +
            "CASE WHEN COUNT(cost)=COUNT(*) THEN ROUND(SUM(CASE WHEN kind='SALES' THEN amount-cost ELSE cost-amount END),2) END grossProfit,u.employee_id employee " +
            "FROM activity a LEFT JOIN users u ON u.id=a.seller GROUP BY a.seller ORDER BY sales DESC")
    List<CommissionBase> commissionBases(long start,long end);

    class Demand {
        public String productId;
        public String name,barcode,unit;
        public double stock,sold,pending;
    }

    @Query("WITH balances AS (SELECT b.product_id pid,SUM(b.quantity) qty FROM stock_balances b " +
            "JOIN stores s ON s.id=b.store_id AND s.is_deleted=0 GROUP BY b.product_id), " +
            "sales AS (SELECT d.product_id pid,SUM(CASE WHEN h.type='SALES' THEN 1 ELSE -1 END * " +
            "d.quantity * CASE WHEN d.conversion_factor>0 THEN d.conversion_factor ELSE 1 END) sold " +
            "FROM invoice_headers h JOIN invoice_details d ON d.invoice_id=h.id AND d.is_deleted=0 " +
            "WHERE h.type IN ('SALES','SALES_RETURN') AND h.status='POSTED' AND h.is_deleted=0 " +
            "AND h.date>:start AND h.date<=:end GROUP BY d.product_id) " +
            ", requested AS (SELECT d.product_id pid,SUM(d.quantity*CASE WHEN d.conversion_factor>0 THEN d.conversion_factor ELSE 1 END) qty " +
            "FROM invoice_headers h JOIN invoice_details d ON d.invoice_id=h.id AND d.is_deleted=0 " +
            "WHERE h.type='PURCHASE' AND h.status='DRAFT' AND h.invoice_number LIKE 'TMP-PUR-R-%' AND h.is_deleted=0 " +
            "AND d.quantity>0 GROUP BY d.product_id) " +
            "SELECT p.name,p.barcode,p.unit_name unit,COALESCE(b.qty,0) stock,s.sold,p.id productId,COALESCE(r.qty,0) pending " +
            "FROM sales s LEFT JOIN requested r ON r.pid=s.pid " +
            "JOIN products p ON p.id=s.pid LEFT JOIN balances b ON b.pid=p.id WHERE p.is_deleted=0 " +
            "AND COALESCE(p.type,'')<>'SERVICE' AND s.sold>0 AND COALESCE(b.qty,0)*30<=s.sold*:lead " +
            "ORDER BY COALESCE(b.qty,0)*1.0/s.sold,p.name,p.id")
    List<Demand> purchaseNeeds(long start,long end,int lead);

    // Recognise the change in receipts capped by the sale left after returns, excluding tax.
    @Query("WITH cash AS (SELECT v.invoice_id id,SUM(v.amount) paid,SUM(CASE WHEN v.date<:start THEN v.amount ELSE 0 END) prior " +
            "FROM vouchers v WHERE v.type='RECEIPT' AND v.is_deleted=0 AND v.date<:end " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entries j WHERE j.reference_id=v.id AND j.reference_type='RECEIPT' AND j.status='REVERSED' AND j.is_deleted=0) GROUP BY v.invoice_id), " +
            "refund AS (SELECT reference_invoice_id id,SUM(net_amount) total,SUM(CASE WHEN date<:start THEN net_amount ELSE 0 END) old " +
            "FROM invoice_headers WHERE type='SALES_RETURN' AND status='POSTED' AND is_deleted=0 AND date<:end GROUP BY reference_invoice_id) " +
            "SELECT ROUND(COALESCE(SUM((MIN(c.paid,MAX(0,h.net_amount-COALESCE(r.total,0)))-MIN(c.prior,MAX(0,h.net_amount-COALESCE(r.old,0)))) " +
            "*(h.net_amount-COALESCE(h.tax_amount,0))/h.net_amount),0),2) FROM invoice_headers h JOIN cash c ON c.id=h.id LEFT JOIN refund r ON r.id=h.id " +
            "WHERE h.type='SALES' AND h.status='POSTED' AND h.is_deleted=0 AND h.user_id=:seller AND h.net_amount>0 AND h.date<:end")
    double collectedBase(String seller,long start,long end);

    @Query("WITH share AS (SELECT invoice_id,SUM(CASE WHEN product_id=:product THEN total ELSE 0 END) part,SUM(total) whole " +
            "FROM invoice_details WHERE is_deleted=0 GROUP BY invoice_id) " +
            "SELECT ROUND(COALESCE(SUM((h.net_amount-COALESCE(h.tax_amount,0))*s.part/s.whole*CASE WHEN h.type='SALES' THEN 1 ELSE -1 END),0),2) " +
            "FROM invoice_headers h JOIN share s ON s.invoice_id=h.id AND s.whole>0 LEFT JOIN invoice_headers o ON o.id=h.reference_invoice_id " +
            "WHERE h.is_deleted=0 AND h.status='POSTED' AND h.date>=:start AND h.date<:end AND ((h.type='SALES' AND h.user_id=:seller) OR " +
            "(h.type='SALES_RETURN' AND o.type='SALES' AND o.user_id=:seller AND o.is_deleted=0 AND o.status='POSTED'))")
    double productBase(String seller,String product,long start,long end);

    class IdleStock {
        public String name, unit, barcode;
        public double quantity, amount;
        public long since;
        public boolean sold;
    }

    @Query("WITH balances AS (SELECT b.product_id pid,SUM(b.quantity) qty FROM stock_balances b " +
            "JOIN stores s ON s.id=b.store_id AND s.is_deleted=0 GROUP BY b.product_id HAVING SUM(b.quantity)>0), " +
            "sales AS (SELECT d.product_id pid,MAX(h.date) lastSale FROM invoice_headers h " +
            "JOIN invoice_details d ON h.id=d.invoice_id AND d.is_deleted=0 AND d.quantity>0 " +
            "WHERE h.type='SALES' AND h.status='POSTED' AND h.is_deleted=0 AND h.date>0 AND h.date<=:now GROUP BY d.product_id), " +
            "receipts AS (SELECT product_id pid,MIN(movement_date) firstIn FROM stock_movements " +
            "WHERE is_deleted=0 AND quantity_in>0 AND movement_date>0 GROUP BY product_id) " +
            "SELECT p.name,p.unit_name AS unit,p.barcode,b.qty AS quantity,b.qty*p.cost_price AS amount," +
            "COALESCE(s.lastSale,r.firstIn) AS since,s.lastSale IS NOT NULL AS sold FROM products p " +
            "JOIN balances b ON b.pid=p.id LEFT JOIN sales s ON s.pid=p.id LEFT JOIN receipts r ON r.pid=p.id " +
            "WHERE p.is_deleted=0 AND COALESCE(p.type,'')<>'SERVICE' AND COALESCE(s.lastSale,r.firstIn)<=:cutoff " +
            "ORDER BY amount DESC,p.name")
    List<IdleStock> idleStock(long now,long cutoff);

    class ProductExpiry {
        public String productId,storeId,day;
    }

    @Query("SELECT id productId,default_store_id storeId,date(expiry_date/1000,'unixepoch') day FROM products " +
            "WHERE is_deleted=0 AND expiry_date>0 AND (:scope IS NULL OR default_store_id=:scope) " +
            "UNION SELECT d.product_id,d.store_id,d.lot_expiry FROM invoice_details d " +
            "JOIN invoice_headers h ON h.id=d.invoice_id WHERE h.type='PURCHASE' AND h.status='POSTED' " +
            "AND h.is_deleted=0 AND d.is_deleted=0 AND d.lot_expiry IS NOT NULL AND (:scope IS NULL OR d.store_id=:scope)")
    List<ProductExpiry> productExpiries(String scope);

    class CountLine {
        public String storeId, storeName, groupName, productId, name, barcode, unit;
        public double quantity;
    }

    @Query("WITH assigned AS (SELECT product_id pid,store_id sid FROM stock_balances " +
            "UNION SELECT id,default_store_id FROM products WHERE default_store_id IS NOT NULL) " +
            "SELECT s.id AS storeId,s.name AS storeName,COALESCE(TRIM(p.category_name),'') AS groupName," +
            "p.id AS productId,p.name AS name,p.barcode AS barcode,p.unit_name AS unit," +
            "COALESCE(SUM(b.quantity),0.0) AS quantity FROM assigned a JOIN products p ON p.id=a.pid " +
            "JOIN stores s ON s.id=a.sid LEFT JOIN stock_balances b ON b.product_id=p.id AND b.store_id=s.id " +
            "WHERE s.is_deleted=0 AND p.is_deleted=0 AND COALESCE(p.type,'')<>'SERVICE' " +
            "AND (:scope IS NULL OR s.id=:scope) GROUP BY s.id,p.id ORDER BY s.name,s.id,groupName,p.name,p.id")
    List<CountLine> countLines(String scope);

    @Query("SELECT EXISTS(SELECT 1 FROM invoice_headers h JOIN invoice_details d ON d.invoice_id=h.id WHERE h.status='DRAFT' AND h.is_deleted=0 AND d.is_deleted=0)")
    boolean hasLocalInvoiceDrafts();

    @Query("SELECT b.name label,CASE WHEN a.is_deleted=0 THEN a.id END target,b.balance recorded,a.current_balance expected FROM boxes b JOIN currencies c ON c.id=b.currency_id LEFT JOIN accounts a ON a.id=b.account_id " +
            "WHERE b.is_deleted=0 AND c.is_base_currency=1 AND (a.id IS NULL OR a.is_deleted=1 OR ROUND(b.balance-a.current_balance,2)<>0)")
    List<Finding> inconsistentBaseBoxes();

    @Query("SELECT GROUP_CONCAT(entry_number, ' / ') FROM journal_entries WHERE status='POSTED' AND is_deleted=0 " +
            "AND reference_id IS NOT NULL AND reference_id<>'' AND reference_type IN ('SALES','SALES_RETURN','PURCHASE','PURCHASE_RETURN','PAYMENT','RECEIPT','COGS','COGS_RETURN') " +
            "GROUP BY reference_type,reference_id HAVING COUNT(*)>1")
    List<String> repeatedDocuments();

    class StockTotals {
        public double valuation, ledger, difference;
    }

    @Query("SELECT valuation,ledger,ROUND(valuation-ledger,2) difference FROM (SELECT " +
            "(SELECT COALESCE(SUM(s.quantity*p.cost_price),0) FROM stock_balances s JOIN products p ON p.id=s.product_id WHERE p.is_deleted=0) valuation, " +
            "(SELECT COALESCE(SUM(l.debit-l.credit),0) FROM journal_entry_lines l JOIN journal_entries e ON e.id=l.journal_entry_id " +
            "JOIN accounts a ON a.id=l.account_id WHERE a.code LIKE '1104%' AND e.status IN ('POSTED','REVERSED') AND l.is_deleted=0 AND e.is_deleted=0) ledger)")
    StockTotals stockTotals();

    class StockGap extends Finding {
        public boolean freeReturn;
        public double difference;
    }

    // Aggregate separately so multiple stock movements and split postings never multiply each other.
    @Query("WITH moves AS (SELECT reference_id ref,SUM((quantity_in-quantity_out)*unit_cost) cost " +
            "FROM stock_movements WHERE is_deleted=0 AND reference_id IS NOT NULL GROUP BY reference_id), " +
            "posted AS (SELECT e.reference_id ref,SUM(l.debit-l.credit) amount FROM journal_entries e " +
            "JOIN journal_entry_lines l ON l.journal_entry_id=e.id JOIN accounts a ON a.id=l.account_id " +
            "WHERE e.is_deleted=0 AND l.is_deleted=0 AND e.status='POSTED' AND a.code LIKE '1104%' GROUP BY e.reference_id) " +
            "SELECT h.invoice_number label,h.id target,COALESCE(m.cost,0) recorded,COALESCE(p.amount,0) expected, " +
            "CASE WHEN h.type='SALES_RETURN' AND COALESCE(h.reference_invoice_id,'')='' THEN 1 ELSE 0 END freeReturn, " +
            "ROUND(COALESCE(m.cost,0)-COALESCE(p.amount,0),2) difference FROM invoice_headers h " +
            "LEFT JOIN moves m ON m.ref=h.id LEFT JOIN posted p ON p.ref=h.id " +
            "WHERE h.status='POSTED' AND h.is_deleted=0 AND h.type IN ('SALES','SALES_RETURN','PURCHASE','PURCHASE_RETURN') " +
            "AND ROUND(COALESCE(m.cost,0)-COALESCE(p.amount,0),2)<>0 ORDER BY ABS(difference) DESC,h.date DESC,h.id")
    List<StockGap> stockGaps();

    @Query("SELECT id FROM invoice_headers WHERE is_synced=0 AND cloud_conflict=1 " +
            "UNION SELECT id FROM vouchers WHERE is_synced=0 AND cloud_conflict=1")
    List<String> disputedIds();

    @Query("SELECT invoice_number FROM invoice_headers WHERE is_synced=0 AND status='POSTED' " +
            "UNION ALL SELECT voucher_number FROM vouchers WHERE is_synced=0 " +
            "UNION ALL SELECT entry_number FROM journal_entries WHERE is_synced=0 " +
            "UNION ALL SELECT shift_number FROM cash_shifts WHERE is_synced=0")
    List<String> waitingDocuments();

    @Query("WITH net AS (SELECT l.account_id AS id, SUM(ROUND(l.debit*100)-ROUND(l.credit*100)) AS amount " +
           "FROM journal_entry_lines l JOIN journal_entries e ON e.id=l.journal_entry_id " +
           "WHERE e.is_deleted=0 AND l.is_deleted=0 AND e.status IN ('POSTED','REVERSED') GROUP BY l.account_id) " +
           "SELECT a.code label,a.id target,a.current_balance recorded,COALESCE(net.amount,0)/100.0*CASE a.nature WHEN 'CREDIT' THEN -1 ELSE 1 END expected FROM accounts a LEFT JOIN net ON net.id=a.id WHERE a.is_deleted=0 AND a.is_leaf=1 " +
           "AND ROUND(a.current_balance*100)<>COALESCE(net.amount,0)*CASE a.nature WHEN 'CREDIT' THEN -1 ELSE 1 END")
    List<Finding> inconsistentAccounts();

    @Query("SELECT p.name label,a.id target,p.current_balance recorded,a.current_balance expected FROM partners p JOIN accounts a ON a.id=p.account_id " +
           "WHERE p.is_deleted=0 AND a.is_deleted=0 AND ROUND(p.current_balance*100)<>ROUND(a.current_balance*100)")
    List<Finding> inconsistentPartners();

    @Query("SELECT COALESCE(shift_number,'—') FROM cash_shifts WHERE status='PENDING_HANDOVER'")
    List<String> pendingHandovers();

    @Query("SELECT COALESCE(NULLIF(e.entry_number,''), '—') label,e.id target,COALESCE(SUM(l.debit),0) recorded,COALESCE(SUM(l.credit),0) expected FROM journal_entries e " +
           "LEFT JOIN journal_entry_lines l ON l.journal_entry_id=e.id AND l.is_deleted=0 " +
           "WHERE e.is_deleted=0 AND e.status IN ('POSTED','REVERSED') GROUP BY e.id " +
           "HAVING COUNT(l.id)<2 OR ROUND(SUM(l.debit)-SUM(l.credit),2)<>0 " +
           "OR ROUND(SUM(l.debit)-e.total_debit,2)<>0 OR ROUND(SUM(l.credit)-e.total_credit,2)<>0")
    List<Finding> suspectEntries();

    @Query("SELECT COALESCE(NULLIF(h.invoice_number,''),'—') label,h.id target,h.net_amount recorded,h.remaining_amount expected FROM invoice_headers h " +
           "WHERE h.is_deleted=0 AND h.status='POSTED' AND h.type IN ('SALES','PURCHASE','SALES_RETURN','PURCHASE_RETURN') " +
           "AND NOT EXISTS (SELECT 1 FROM journal_entries e WHERE e.reference_id=h.id AND e.reference_type=h.type " +
           "AND e.status='POSTED' AND e.is_deleted=0)")
    List<Finding> missingInvoiceEntries();

    String PENDING_BY_TYPE =
            "SELECT 0 AS kind,0 AS bucket,COUNT(*) AS amount FROM invoice_headers WHERE is_synced=0 AND status='POSTED' UNION ALL " +
            "SELECT 1 AS kind,0 AS bucket,COUNT(*) AS amount FROM vouchers WHERE is_synced=0 UNION ALL " +
            "SELECT 2 AS kind,0 AS bucket,COUNT(*) AS amount FROM cash_shifts WHERE is_synced=0 UNION ALL " +
            "SELECT 3 AS kind,0 AS bucket,COUNT(*) AS amount FROM journal_entries WHERE is_synced=0 UNION ALL " +
            "SELECT 4 AS kind,1 AS bucket,COUNT(*) AS amount FROM stock_movements WHERE is_synced=0 UNION ALL " +
            "SELECT 5 AS kind,2 AS bucket,COUNT(*) AS amount FROM accounts WHERE is_synced=0 UNION ALL " +
            "SELECT 6 AS kind,2 AS bucket,COUNT(*) AS amount FROM boxes WHERE is_synced=0 UNION ALL " +
            "SELECT 7 AS kind,2 AS bucket,COUNT(*) AS amount FROM partners WHERE is_synced=0 UNION ALL " +
            "SELECT 8 AS kind,2 AS bucket,COUNT(*) AS amount FROM employees WHERE is_synced=0 UNION ALL " +
            "SELECT 9 AS kind,2 AS bucket,COUNT(*) AS amount FROM currencies WHERE is_synced=0 UNION ALL " +
            "SELECT 10 AS kind,2 AS bucket,COUNT(*) AS amount FROM stores WHERE is_synced=0 UNION ALL " +
            "SELECT 11 AS kind,2 AS bucket,COUNT(*) AS amount FROM products WHERE is_synced=0 UNION ALL " +
            "SELECT 12 AS kind,2 AS bucket,COUNT(*) AS amount FROM users WHERE member_request IS NOT NULL AND is_deleted=0";

    @Query("SELECT SUM(amount) FROM ("+PENDING_BY_TYPE+")")
    long pendingUploads();

    @Query("SELECT amount FROM ("+PENDING_BY_TYPE+") ORDER BY kind")
    List<Long> pendingTypes();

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