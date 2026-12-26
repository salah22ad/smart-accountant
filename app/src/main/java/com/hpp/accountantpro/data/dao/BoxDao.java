package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;
import com.hpp.accountantpro.data.entities.Box;
import java.util.List;

@Dao
public interface BoxDao {
    // Check both cached balances and posted lines. An opening remains final even after spending it.
    String ELIGIBLE = "SELECT b.id FROM boxes b JOIN accounts a ON a.id=b.account_id " +
            "WHERE b.is_deleted=0 AND a.is_deleted=0 AND a.is_active=1 AND a.is_leaf=1 " +
            "AND b.balance=0 AND a.current_balance=0 " +
            "AND NOT EXISTS (SELECT 1 FROM boxes other WHERE other.account_id=a.id AND other.is_deleted=0 AND other.id<>b.id) " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entries j WHERE j.reference_type='OPENING' AND j.reference_id=a.id AND j.is_deleted=0) " +
            "AND NOT EXISTS (SELECT 1 FROM journal_entry_lines l JOIN journal_entries j ON j.id=l.journal_entry_id " +
            "WHERE l.account_id=a.id AND l.is_deleted=0 AND j.is_deleted=0 AND j.status IN ('POSTED','REVERSED')) " +
            "AND NOT EXISTS (SELECT 1 FROM vouchers v WHERE (v.box_id=b.id OR v.account_id=a.id) AND v.is_deleted=0) " +
            "AND NOT EXISTS (SELECT 1 FROM invoice_headers h WHERE h.box_id=b.id AND h.is_deleted=0 " +
            "AND h.status IN ('POSTED','REVERSED') AND h.paid_amount<>0) " +
            "AND NOT EXISTS (SELECT 1 FROM cash_shifts s WHERE s.box_id=b.id AND " +
            "(s.opening_balance<>0 OR s.actual_closing_balance<>0 OR s.transit_amount<>0 OR s.variance<>0))";

    @Query(ELIGIBLE)
    LiveData<List<String>> eligibleOpenings();

    @Query("SELECT EXISTS (" + ELIGIBLE + " AND b.id=:id)")
    boolean canOpen(String id);


    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(Box box);

    @Update
    void update(Box box);

    @Query("SELECT * FROM boxes WHERE is_deleted = 0 ORDER BY name ASC")
    LiveData<List<Box>> getAllBoxes();

    @Query("SELECT * FROM boxes WHERE id = :id LIMIT 1")
    LiveData<Box> getBoxById(String id);

    @Query("UPDATE boxes SET balance = balance + :amount WHERE id = :boxId")
    void updateBoxBalance(String boxId, double amount);

    @Query("SELECT COALESCE(SUM(balance), 0.0) FROM boxes WHERE id = :boxId AND is_deleted = 0")
    double getCurrentBalance(String boxId);

    @Query("SELECT * FROM boxes")
    List<Box> getAllBoxesSync();

    @Query("SELECT * FROM boxes WHERE currency_id = :currencyId AND is_deleted = 0 ORDER BY name ASC")
    LiveData<List<Box>> getBoxesByCurrency(String currencyId);

    @Query("SELECT * FROM boxes WHERE id = :id LIMIT 1")
    Box getBoxByIdSync(String id);

    @Query("SELECT account_id FROM boxes WHERE id = :boxId LIMIT 1")
    String getAccountIdByBoxId(String boxId);

    // الصناديق النشطة فقط (للواجهات والمحرك) — تبقى getAllBoxesSync شاملة للمزامنة والزرع
    @Query("SELECT * FROM boxes WHERE is_deleted = 0 ORDER BY name ASC")
    List<Box> getAllActiveBoxesSync();

    @Query("SELECT * FROM boxes WHERE account_id = :accountId AND is_deleted = 0 LIMIT 1")
    Box getBoxByAccountIdSync(String accountId);

    @Query("SELECT * FROM boxes WHERE is_synced = 0")
    List<Box> getUnsyncedBoxesSync();

    @Query("UPDATE boxes SET is_synced = 1 WHERE id = :id")
    void markSyncedSync(String id);

    @Query("UPDATE boxes SET balance = :balance WHERE id = :boxId")
    void setBoxBalanceSync(String boxId, double balance);

    @Query("DELETE FROM boxes WHERE id = :id")
    void deleteBoxByIdSync(String id);

    // ===== Guest Migration (Phase 2.2) =====
    @Query("UPDATE boxes SET is_synced = 0, updated_at = :now WHERE is_deleted = 0")
    void markAllBoxesUnsyncedSync(long now);
}
