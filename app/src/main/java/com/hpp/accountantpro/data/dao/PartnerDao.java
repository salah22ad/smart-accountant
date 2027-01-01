package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;
import com.hpp.accountantpro.data.entities.Partner;
import java.util.List;

@Dao
public interface PartnerDao {
    class PaymentRecord {
        public String invoice;
        public long issued,paid,due;
        public double amount;
    }

    @Query("SELECT h.id invoice,h.date issued,v.date paid,CASE WHEN h.installment_count<=1 AND h.due_date>=h.date THEN h.due_date ELSE 0 END due,v.amount " +
            "FROM invoice_headers h JOIN vouchers v ON v.invoice_id=h.id " +
            "WHERE h.partner_id=:partner AND h.type='SALES' AND h.status='POSTED' AND h.is_deleted=0 " +
            "AND v.type='RECEIPT' AND v.is_deleted=0 AND v.amount>0 AND v.date>=h.date AND v.date BETWEEN :start AND :end " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entries j WHERE j.reference_type='RECEIPT' AND j.reference_id=v.id " +
            "AND j.is_deleted=0 AND (j.status='REVERSED' OR EXISTS (SELECT 1 FROM journal_entries rev " +
            "WHERE rev.reference_type='REVERSAL' AND rev.reference_id=j.id AND rev.status='POSTED' AND rev.is_deleted=0)))")
    List<PaymentRecord> paymentHistory(String partner,long start,long end);

    @Query("SELECT MIN(date) FROM invoice_headers WHERE partner_id=:partner AND type='SALES' AND status='POSTED' AND is_deleted=0 AND date>0 AND date<=:now")
    Long firstCustomerSale(String partner,long now);

    @Query("SELECT * FROM partners")
    List<Partner> includingArchivedForImport();

    @Insert
    void insert(Partner partner);

    @Update
    void update(Partner partner);

    @Query("SELECT * FROM partners WHERE id = :id LIMIT 1")
    Partner getPartnerByIdSync(String id);

    @Query("SELECT * FROM partners WHERE is_deleted = 0 ORDER BY name ASC")
    LiveData<List<Partner>> getAllPartners();

    @Query("SELECT * FROM partners WHERE is_deleted = 0 AND (type = 'CUSTOMER' OR type = 'BOTH') ORDER BY name ASC")
    LiveData<List<Partner>> getAllCustomers();

    @Query("SELECT * FROM partners WHERE is_deleted = 0 AND (type = 'SUPPLIER' OR type = 'BOTH') ORDER BY name ASC")
    LiveData<List<Partner>> getAllSuppliers();

    @Query("SELECT account_id FROM partners WHERE id = :partnerId LIMIT 1")
    String getAccountId(String partnerId);

    @Query("UPDATE partners SET current_balance = current_balance - :amount WHERE id = :partnerId")
    void decreaseBalance(String partnerId, double amount);

    @Query("SELECT * FROM partners WHERE id = :partnerId LIMIT 1")
    LiveData<Partner> getPartnerById(String partnerId);

    @Query("UPDATE partners SET current_balance = current_balance + :amount WHERE id = :partnerId")
    void increaseBalance(String partnerId, double amount);

    @Query("SELECT * FROM partners WHERE is_deleted = 0 ORDER BY name ASC")
    List<Partner> getAllPartnersSync();

    @Query("SELECT * FROM partners WHERE is_synced = 0")
    List<Partner> getUnsyncedPartnersSync();

    @Query("UPDATE partners SET is_synced = 1 WHERE id = :id")
    void markSyncedSync(String id);

    @Query("UPDATE partners SET current_balance = :balance WHERE id = :partnerId")
    void setPartnerBalanceSync(String partnerId, double balance);

    @Query("SELECT p.id AS id, p.name AS name, p.phone AS phone, p.type AS type, " +
            "p.account_id AS accountId, p.current_balance AS currentBalance, p.credit_limit AS creditLimit, " +
            "MAX(" +
            "COALESCE((SELECT MAX(h.date) FROM invoice_headers h WHERE h.partner_id = p.id AND h.status = 'POSTED' AND h.is_deleted = 0), 0), " +
            "COALESCE((SELECT MAX(v.date) FROM vouchers v WHERE v.partner_id = p.id AND v.is_deleted = 0 " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entries je " +
            "WHERE je.reference_id = v.id AND je.status = 'REVERSED' AND je.is_deleted = 0 " +
            "AND je.reference_type IN ('RECEIPT', 'PAYMENT'))), 0)" +
            ") AS lastActivityDate " +
            "FROM partners p " +
            "WHERE p.is_deleted = 0 AND ABS(p.current_balance) > 0.005 " +
            "ORDER BY ABS(p.current_balance) DESC")
    List<PartnerDebtRow> getPartnersWithDebtSync();

    @Query("SELECT p.id AS partnerId, h.id AS source, COALESCE(v.invoice_id,h.reference_invoice_id) AS target, " +
            "v.debt_split AS split, " +
            "COALESCE(h.invoice_number,e.entry_number) AS label, COALESCE(h.due_date,h.date,e.entry_date) AS due, " +
            "COALESCE(h.installment_count,0) installments,COALESCE(h.financed_cents,0) principal, " +
            "CASE WHEN a.nature='CREDIT' THEN l.credit-l.debit ELSE l.debit-l.credit END AS amount " +
            "FROM partners p JOIN accounts a ON a.id=p.account_id JOIN journal_entry_lines l ON l.account_id=a.id " +
            "JOIN journal_entries e ON e.id=l.journal_entry_id " +
            "LEFT JOIN invoice_headers h ON h.id=e.reference_id AND e.reference_type IN ('SALES','PURCHASE','SALES_RETURN','PURCHASE_RETURN') " +
            "LEFT JOIN vouchers v ON v.id=e.reference_id AND e.reference_type IN ('RECEIPT','PAYMENT') " +
            "WHERE e.status='POSTED' AND COALESCE(e.reference_type,'')!='REVERSAL' AND e.is_deleted=0 AND l.is_deleted=0 " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entries rev WHERE rev.reference_type='REVERSAL' " +
            "AND rev.reference_id=e.id AND rev.status='POSTED' AND rev.is_deleted=0) " +
            "AND p.is_deleted=0 AND ABS(p.current_balance)>0.005 ORDER BY e.entry_date,e.id,l.id")
    List<com.hpp.accountantpro.utils.DebtAging.Movement> debtMovements();

    @Query("SELECT p.id AS partnerId, h.id AS source, COALESCE(v.invoice_id,h.reference_invoice_id) AS target, " +
            "v.debt_split AS split, " +
            "COALESCE(h.invoice_number,e.entry_number) AS label, COALESCE(h.due_date,h.date,e.entry_date) AS due, " +
            "COALESCE(h.installment_count,0) installments,COALESCE(h.financed_cents,0) principal, " +
            "CASE WHEN a.nature='CREDIT' THEN l.credit-l.debit ELSE l.debit-l.credit END AS amount " +
            "FROM partners p JOIN accounts a ON a.id=p.account_id JOIN journal_entry_lines l ON l.account_id=a.id " +
            "JOIN journal_entries e ON e.id=l.journal_entry_id " +
            "LEFT JOIN invoice_headers h ON h.id=e.reference_id AND e.reference_type IN ('SALES','PURCHASE','SALES_RETURN','PURCHASE_RETURN') " +
            "LEFT JOIN vouchers v ON v.id=e.reference_id AND e.reference_type IN ('RECEIPT','PAYMENT') " +
            "WHERE e.status='POSTED' AND COALESCE(e.reference_type,'')!='REVERSAL' AND e.is_deleted=0 AND l.is_deleted=0 " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entries rev WHERE rev.reference_type='REVERSAL' " +
            "AND rev.reference_id=e.id AND rev.status='POSTED' AND rev.is_deleted=0) " +
            "AND p.id=:partner AND p.is_deleted=0 AND ABS(p.current_balance)>0.005 ORDER BY e.entry_date,e.id,l.id")
    List<com.hpp.accountantpro.utils.DebtAging.Movement> customerMovements(String partner);

    class PartnerDebtRow {
        @androidx.room.Ignore public com.hpp.accountantpro.utils.DebtAging aging;
        public String id;
        public String name;
        public String phone;
        public String type;
        public String accountId;
        public double currentBalance;
        public double creditLimit;
        public long lastActivityDate;
    }

    // ===== Guest Migration (Phase 2.2) =====
    // partners has NO owner column; ownership is company-scoped via the sync engine.
    @Query("UPDATE partners SET is_synced = 0, updated_at = :now WHERE is_deleted = 0")
    void markAllPartnersUnsyncedSync(long now);
}
