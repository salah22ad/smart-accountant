package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;
import com.hpp.accountantpro.data.entities.JournalEntry;
import com.hpp.accountantpro.data.entities.JournalEntryLine;
import com.hpp.accountantpro.data.models.LedgerLineItem;
import com.hpp.accountantpro.data.models.TrialBalanceRow;
import java.util.List;

@Dao
public interface JournalDao {
    @Query("SELECT EXISTS(SELECT 1 FROM journal_entries e WHERE e.is_deleted=0 AND e.status='POSTED' " +
            "AND e.reference_type='OPENING' AND (e.reference_id=:account OR EXISTS(SELECT 1 FROM journal_entry_lines l " +
            "WHERE l.journal_entry_id=e.id AND l.account_id=:account AND l.is_deleted=0)))")
    boolean hasPostedOpening(String account);

    class PayrollSource {
        public String id, number, kind, description;
        public long posted, cents;
    }

    @Query("SELECT e.id,e.entry_number AS number,e.description,e.entry_date AS posted, " +
            "CASE WHEN e.reference_type='PAYMENT' THEN 'advance' ELSE 'shortage' END AS kind, " +
            "CAST(ROUND(l.debit*100) AS INTEGER) AS cents FROM journal_entries e " +
            "JOIN journal_entry_lines l ON l.journal_entry_id=e.id AND l.account_id=:account AND l.is_deleted=0 " +
            "WHERE e.is_deleted=0 AND e.is_synced=1 AND e.status='POSTED' AND e.entry_date BETWEEN 1 AND :until " +
            "AND l.debit>0 AND l.credit=0 AND e.reference_type IN ('PAYMENT','SHIFT_SHORTAGE','SHIFT_HANDOVER_SHORTAGE'," +
            "'SHIFT_REALLOC_SHIFT_SHORTAGE','SHIFT_REALLOC_SHIFT_HANDOVER_SHORTAGE') " +
            "AND NOT EXISTS(SELECT 1 FROM journal_entries r WHERE r.is_deleted=0 AND r.status='POSTED' AND " +
            "((r.reference_type='REVERSAL' AND r.reference_id=e.id) OR " +
            "(r.reference_id=e.reference_id AND r.reference_type='SHIFT_REALLOC_' || e.reference_type))) " +
            "ORDER BY e.entry_date,e.id")
    List<PayrollSource> payrollSources(String account,long until);

    @Query("WITH anchor AS (SELECT created_at FROM journal_entries WHERE reference_id=:invoice " +
           "AND is_deleted=0 AND status='POSTED' ORDER BY created_at LIMIT 1) " +
           "SELECT (SELECT COALESCE(SUM(l.debit-l.credit),0) FROM journal_entry_lines l " +
           "JOIN journal_entries e ON e.id=l.journal_entry_id WHERE l.account_id=:account " +
           "AND l.is_deleted=0 AND e.is_deleted=0 AND e.status IN ('POSTED','REVERSED') " +
           "AND e.created_at < anchor.created_at) FROM anchor")
    Double beforeInvoice(String account,String invoice);


    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertEntry(JournalEntry entry);

    @Update
    void updateEntry(JournalEntry entry);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertLines(List<JournalEntryLine> lines);

    @Query("SELECT * FROM journal_entries WHERE is_deleted = 0 ORDER BY entry_date DESC, created_at DESC")
    LiveData<List<JournalEntry>> getAllEntries();

    // Link by the actual shift and document IDs, including cross-midnight shifts.
    @Query("WITH selected AS (SELECT id,user_id FROM cash_shifts WHERE (:manager=1 OR user_id=:uid) " +
            "AND ((:shift IS NULL AND status='OPEN' AND user_id=:uid) OR id=:shift) ORDER BY opened_at DESC LIMIT 1), " +
            "refs AS (SELECT h.id FROM invoice_headers h JOIN selected s ON h.shift_id=s.id AND h.user_id=s.user_id " +
            "UNION SELECT v.id FROM vouchers v JOIN selected s ON v.shift_id=s.id AND v.user_id=s.user_id " +
            "UNION SELECT id FROM selected UNION SELECT :shift WHERE :manager=1 AND :shift IS NOT NULL " +
            "AND EXISTS(SELECT 1 FROM journal_entries WHERE reference_id=:shift AND reference_type GLOB 'SHIFT_*')), " +
            "direct AS (SELECT id FROM journal_entries WHERE reference_id IN (SELECT id FROM refs) AND is_deleted=0 " +
            "AND (:manager=1 OR (user_id=:uid AND reference_type NOT IN ('COGS','COGS_RETURN')))) " +
            "SELECT * FROM journal_entries WHERE is_deleted=0 AND (id IN (SELECT id FROM direct) " +
            "OR (reference_type='REVERSAL' AND reference_id IN (SELECT id FROM direct) AND (:manager=1 OR user_id=:uid))) " +
            "ORDER BY entry_date DESC,created_at DESC")
    LiveData<List<JournalEntry>> observeShiftEntries(String uid, String shift, boolean manager);

    @Query("SELECT * FROM journal_entries WHERE id = :id LIMIT 1")
    JournalEntry getEntryByIdSync(String id);

    @Query("SELECT * FROM journal_entries WHERE reference_id = :referenceId AND is_deleted = 0 ORDER BY entry_date DESC")
    List<JournalEntry> getEntriesByReferenceSync(String referenceId);

    @Query("SELECT * FROM journal_entry_lines WHERE journal_entry_id = :entryId ORDER BY line_order ASC")
    List<JournalEntryLine> getLinesByEntryIdSync(String entryId);

    @Query("SELECT * FROM journal_entry_lines WHERE is_deleted = 0 ORDER BY line_order ASC")
    List<JournalEntryLine> getAllLinesSync();

    @Query("SELECT l.* FROM journal_entry_lines l JOIN journal_entries e ON e.id=l.journal_entry_id " +
            "WHERE l.is_deleted=0 AND e.is_deleted=0 AND e.status='POSTED' " +
            "AND (e.reference_type IN ('TRANSFER','OPENING','RECEIPT','PAYMENT','SALES_RETURN','PURCHASE_RETURN') " +
            "OR e.reference_type LIKE 'SHIFT_%') ORDER BY l.line_order")
    List<JournalEntryLine> cashReplayLines();

    @Query("SELECT * FROM journal_entries WHERE is_deleted=0 AND status='POSTED' " +
            "AND reference_type IN ('RECEIPT','PAYMENT','SALES_RETURN','PURCHASE_RETURN') ORDER BY entry_date DESC")
    List<JournalEntry> cashReferences();

    @Query("SELECT * FROM journal_entry_lines WHERE journal_entry_id = :entryId ORDER BY line_order ASC")
    LiveData<List<JournalEntryLine>> getLinesByEntryId(String entryId);

    @Query("SELECT e.id AS entry_id, e.entry_number, e.entry_date, e.reference_type, e.reference_id, " +
           "e.description AS entry_description, l.description AS line_description, e.status, " +
           "l.debit, l.credit, l.account_id " +
           "FROM journal_entry_lines l " +
           "INNER JOIN journal_entries e ON l.journal_entry_id = e.id " +
           "WHERE l.account_id = :accountId AND l.is_deleted = 0 AND e.is_deleted = 0 AND e.status IN ('POSTED','REVERSED') " +
           "AND e.entry_date BETWEEN :fromDate AND :toDate " +
           "ORDER BY e.entry_date ASC, l.line_order ASC")
    List<LedgerLineItem> getAccountLedgerSync(String accountId, long fromDate, long toDate);

    @Query("SELECT COALESCE(SUM(l.debit - l.credit), 0.0) " +
           "FROM journal_entry_lines l " +
           "INNER JOIN journal_entries e ON l.journal_entry_id = e.id " +
           "WHERE l.account_id = :accountId AND l.is_deleted = 0 AND e.is_deleted = 0 AND e.status IN ('POSTED','REVERSED') " +
           "AND e.entry_date < :beforeDate")
    double getOpeningNetDebitBeforeSync(String accountId, long beforeDate);

    @Query("SELECT a.id AS account_id, a.code AS account_code, a.name AS account_name, " +
           "a.type AS account_type, a.nature AS account_nature, " +
           "COALESCE(SUM(CASE WHEN e.id IS NOT NULL THEN l.debit ELSE 0.0 END), 0.0) AS total_debit, " +
           "COALESCE(SUM(CASE WHEN e.id IS NOT NULL THEN l.credit ELSE 0.0 END), 0.0) AS total_credit, " +
           "a.current_balance AS current_balance " +
           "FROM accounts a " +
           "LEFT JOIN journal_entry_lines l ON a.id = l.account_id AND l.is_deleted = 0 " +
           "LEFT JOIN journal_entries e ON l.journal_entry_id = e.id AND e.is_deleted = 0 AND e.status IN ('POSTED','REVERSED') " +
           "AND e.entry_date BETWEEN :fromDate AND :toDate " +
           "WHERE a.is_leaf = 1 AND a.is_deleted = 0 " +
           "GROUP BY a.id " +
           "ORDER BY a.code ASC")
    List<TrialBalanceRow> getTrialBalanceSync(long fromDate, long toDate);

    @Query("SELECT a.id AS account_id, a.code AS account_code, a.name AS account_name, " +
           "a.type AS account_type, a.nature AS account_nature, " +
           "COALESCE(SUM(CASE WHEN e.id IS NOT NULL THEN l.debit ELSE 0.0 END), 0.0) AS total_debit, " +
           "COALESCE(SUM(CASE WHEN e.id IS NOT NULL THEN l.credit ELSE 0.0 END), 0.0) AS total_credit, " +
           "a.current_balance AS current_balance " +
           "FROM accounts a " +
           "LEFT JOIN journal_entry_lines l ON a.id = l.account_id AND l.is_deleted = 0 " +
           "LEFT JOIN journal_entries e ON l.journal_entry_id = e.id AND e.is_deleted = 0 AND e.status IN ('POSTED','REVERSED') " +
           "AND COALESCE(e.reference_type,'')!='YEAR_CLOSING' AND e.entry_date BETWEEN :fromDate AND :toDate " +
           "WHERE a.is_leaf = 1 AND a.is_deleted = 0 " +
           "GROUP BY a.id " +
           "ORDER BY a.code ASC")
    List<TrialBalanceRow> getPerformanceSync(long fromDate, long toDate);

    @Query("SELECT * FROM journal_entries WHERE entry_number = :entryNumber LIMIT 1")
    JournalEntry getEntryByNumberSync(String entryNumber);

    @Query("SELECT * FROM journal_entries WHERE is_synced = 0 ORDER BY entry_date ASC")
    List<JournalEntry> getUnsyncedEntriesSync();

    @Query("UPDATE journal_entries SET is_synced = 1 WHERE id = :id")
    void markEntrySyncedSync(String id);

    @Query("DELETE FROM journal_entry_lines WHERE journal_entry_id = :entryId")
    void deleteLinesByEntryIdSync(String entryId);

    @Query("SELECT * FROM journal_entries WHERE reference_type = :refType AND is_deleted = 0")
    List<JournalEntry> getEntriesByReferenceTypeSync(String refType);

    @Query("SELECT COUNT(*) FROM journal_entries WHERE is_deleted = 0")
    int countActiveEntriesSync();

    // معرّفات السندات التي عُكست قيودها (مصفاة من NULL والفراغ)
    @Query("UPDATE journal_entries SET status='REVERSED', reversed_by_entry_id=" +
            "(SELECT r.id FROM journal_entries r WHERE r.reference_type='REVERSAL' AND r.reference_id=journal_entries.id " +
            "AND r.status='POSTED' AND r.is_deleted=0 ORDER BY r.id LIMIT 1) " +
            "WHERE status='POSTED' AND is_deleted=0 AND reference_type!='REVERSAL' AND EXISTS " +
            "(SELECT 1 FROM journal_entries r WHERE r.reference_type='REVERSAL' AND r.reference_id=journal_entries.id " +
            "AND r.status='POSTED' AND r.is_deleted=0)")
    int deriveReversals();

    @Query("SELECT reference_id FROM journal_entries WHERE status = 'REVERSED' " +
            "AND EXISTS (SELECT 1 FROM journal_entries r WHERE r.reference_type='REVERSAL' " +
            "AND r.reference_id=journal_entries.id AND r.is_deleted=0 AND r.status='POSTED') " +
            " AND is_deleted = 0 AND reference_type IN ('RECEIPT', 'PAYMENT') AND reference_id IS NOT NULL AND TRIM(reference_id) != ''")
    List<String> getReversedVoucherIdsSync();

    @Query("SELECT l.account_id AS accountId, " +
           "COALESCE(SUM(l.debit), 0.0) AS sumDebit, " +
           "COALESCE(SUM(l.credit), 0.0) AS sumCredit " +
           "FROM journal_entry_lines l " +
           "INNER JOIN journal_entries e ON l.journal_entry_id = e.id " +
           "WHERE l.is_deleted = 0 AND e.is_deleted = 0 AND e.status IN ('POSTED','REVERSED') " +
           "GROUP BY l.account_id")
    List<AccountTotalRow> getAccountTotalsSync();

    class AccountTotalRow {
        public String accountId;
        public double sumDebit;
        public double sumCredit;
    }

    // ===== Usage Limit: count manual journal entries only (not auto-generated from invoices) =====
    @Query("SELECT COUNT(*) FROM journal_entries WHERE reference_type IN ('MANUAL','TRANSFER','STOCK_AUDIT','SHIFT_CLOSE') AND is_deleted = 0")
    int countManualJournalEntriesSync();
    
    // Count all manual + reversal entries
    @Query("SELECT COUNT(*) FROM journal_entries WHERE reference_type IN ('MANUAL', 'REVERSAL') AND is_deleted = 0")
    int countAllManualAndReversalEntriesSync();

    // ===== Guest Data Check (Phase 2.2) =====
    @Query("SELECT COUNT(*) FROM journal_entries WHERE reference_type = 'MANUAL' AND is_deleted = 0")
    int countManualJournalsForGuestCheckSync();

    // ===== Guest Migration (Phase 2.2) =====
    @Query("UPDATE journal_entries SET user_id = :newOwnerId, is_synced = 0, updated_at = :now WHERE is_deleted = 0")
    void updateAllJournalsOwnerSync(String newOwnerId, long now);
    
    @Query("DELETE FROM journal_entries WHERE is_deleted = 0")
    void deleteAllJournalsSync();
}
