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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertEntry(JournalEntry entry);

    @Update
    void updateEntry(JournalEntry entry);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertLines(List<JournalEntryLine> lines);

    @Query("SELECT * FROM journal_entries WHERE is_deleted = 0 ORDER BY entry_date DESC, created_at DESC")
    LiveData<List<JournalEntry>> getAllEntries();

    @Query("SELECT * FROM journal_entries WHERE id = :id LIMIT 1")
    JournalEntry getEntryByIdSync(String id);

    @Query("SELECT * FROM journal_entries WHERE reference_id = :referenceId AND is_deleted = 0 ORDER BY entry_date DESC")
    List<JournalEntry> getEntriesByReferenceSync(String referenceId);

    @Query("SELECT * FROM journal_entry_lines WHERE journal_entry_id = :entryId ORDER BY line_order ASC")
    List<JournalEntryLine> getLinesByEntryIdSync(String entryId);

    @Query("SELECT * FROM journal_entry_lines WHERE journal_entry_id = :entryId ORDER BY line_order ASC")
    LiveData<List<JournalEntryLine>> getLinesByEntryId(String entryId);

    @Query("SELECT e.id AS entry_id, e.entry_number, e.entry_date, e.reference_type, e.reference_id, " +
           "e.description AS entry_description, l.description AS line_description, e.status, " +
           "l.debit, l.credit, l.account_id " +
           "FROM journal_entry_lines l " +
           "INNER JOIN journal_entries e ON l.journal_entry_id = e.id " +
           "WHERE l.account_id = :accountId AND l.is_deleted = 0 AND e.is_deleted = 0 " +
           "AND e.entry_date BETWEEN :fromDate AND :toDate " +
           "ORDER BY e.entry_date ASC, l.line_order ASC")
    List<LedgerLineItem> getAccountLedgerSync(String accountId, long fromDate, long toDate);

    @Query("SELECT COALESCE(SUM(l.debit - l.credit), 0.0) " +
           "FROM journal_entry_lines l " +
           "INNER JOIN journal_entries e ON l.journal_entry_id = e.id " +
           "WHERE l.account_id = :accountId AND l.is_deleted = 0 AND e.is_deleted = 0 " +
           "AND e.entry_date < :beforeDate")
    double getOpeningNetDebitBeforeSync(String accountId, long beforeDate);

    @Query("SELECT a.id AS account_id, a.code AS account_code, a.name AS account_name, " +
           "a.type AS account_type, a.nature AS account_nature, " +
           "COALESCE(SUM(CASE WHEN e.id IS NOT NULL THEN l.debit ELSE 0.0 END), 0.0) AS total_debit, " +
           "COALESCE(SUM(CASE WHEN e.id IS NOT NULL THEN l.credit ELSE 0.0 END), 0.0) AS total_credit, " +
           "a.current_balance AS current_balance " +
           "FROM accounts a " +
           "LEFT JOIN journal_entry_lines l ON a.id = l.account_id AND l.is_deleted = 0 " +
           "LEFT JOIN journal_entries e ON l.journal_entry_id = e.id AND e.is_deleted = 0 " +
           "AND e.entry_date BETWEEN :fromDate AND :toDate " +
           "WHERE a.is_leaf = 1 AND a.is_deleted = 0 " +
           "GROUP BY a.id " +
           "ORDER BY a.code ASC")
    List<TrialBalanceRow> getTrialBalanceSync(long fromDate, long toDate);
}
