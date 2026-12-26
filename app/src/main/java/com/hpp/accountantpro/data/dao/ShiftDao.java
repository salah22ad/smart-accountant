package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.hpp.accountantpro.data.entities.CashShift;

import java.util.List;

@Dao
public interface ShiftDao {
    @Query("SELECT * FROM journal_entries j WHERE j.is_deleted=0 AND j.status='POSTED' " +
           "AND j.reference_type IN ('SHIFT_SHORTAGE','SHIFT_HANDOVER_SHORTAGE') " +
           "AND NOT EXISTS (SELECT 1 FROM journal_entries a WHERE a.reference_id=j.reference_id " +
           "AND a.reference_type=('SHIFT_REALLOC_'||j.reference_type) AND a.is_deleted=0) ORDER BY j.entry_date DESC")
    LiveData<List<com.hpp.accountantpro.data.entities.JournalEntry>> shortages();

    @Query("SELECT * FROM journal_entries j WHERE j.is_deleted=0 AND j.status='POSTED' AND j.reference_type GLOB 'SHIFT_*' " +
           "AND NOT EXISTS(SELECT 1 FROM cash_shifts s WHERE s.id=j.reference_id) ORDER BY j.entry_date DESC")
    LiveData<List<com.hpp.accountantpro.data.entities.JournalEntry>> missingShiftEntries();

    @Query("SELECT COUNT(*) FROM cash_shifts WHERE status IN ('CLOSED','PENDING_HANDOVER')")
    int completedCount();

    @Query("SELECT id FROM cash_shifts WHERE user_id=:uid AND status='OPEN' ORDER BY opened_at DESC LIMIT 1")
    LiveData<String> observeOpenId(String uid);

    @Query("UPDATE cash_shifts SET is_synced=1 WHERE id=:id AND updated_at=:stamp AND status=:state")
    void markUploaded(String id,long stamp,String state);


    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(CashShift shift);

    @Update
    void update(CashShift shift);

    @Query("SELECT * FROM cash_shifts WHERE id = :shiftId LIMIT 1")
    CashShift getByIdSync(String shiftId);

    @Query("SELECT * FROM cash_shifts WHERE user_id = :userId AND status = 'OPEN' ORDER BY opened_at DESC LIMIT 1")
    CashShift getOpenShiftForUserSync(String userId);

    @Query("SELECT * FROM cash_shifts WHERE box_id = :boxId AND status = 'OPEN' ORDER BY opened_at DESC LIMIT 1")
    CashShift getOpenShiftForBoxSync(String boxId);

    @Query("SELECT * FROM cash_shifts WHERE status = 'PENDING_HANDOVER' ORDER BY closed_at DESC")
    LiveData<List<CashShift>> getPendingHandoverShifts();

    @Query("SELECT * FROM cash_shifts WHERE status = 'PENDING_HANDOVER' ORDER BY closed_at DESC")
    List<CashShift> getPendingHandoverShiftsSync();

    @Query("SELECT * FROM cash_shifts ORDER BY opened_at DESC")
    LiveData<List<CashShift>> getAllShifts();

    @Query("SELECT * FROM cash_shifts WHERE is_synced = 0 ORDER BY updated_at ASC")
    List<CashShift> getUnsyncedShiftsSync();

    @Query("SELECT * FROM invoice_headers WHERE shift_id = :id AND status='POSTED' AND is_deleted=0")
    List<com.hpp.accountantpro.data.entities.InvoiceHeader> invoices(String id);

    @Query("SELECT * FROM vouchers WHERE shift_id = :id AND is_deleted=0 AND NOT EXISTS " +
            "(SELECT 1 FROM journal_entries j WHERE j.reference_id=vouchers.id AND j.status='REVERSED' AND j.is_deleted=0)")
    List<com.hpp.accountantpro.data.entities.Voucher> vouchers(String id);
}
